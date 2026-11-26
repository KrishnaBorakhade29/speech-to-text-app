const API = '/api/transcriptions';
const SLICE_MS = 4000;          // length of each audio clip sent for transcription

const $ = (id) => document.getElementById(id);

// ---------- live recording ----------

let stream = null;
let socket = null;
let currentRecorder = null;
let recording = false;
let pending = 0;                // clips sent but not answered yet
let startedAt = 0;

function pickMimeType() {
    const options = ['audio/webm;codecs=opus', 'audio/webm', 'audio/mp4'];
    return options.find((t) => window.MediaRecorder && MediaRecorder.isTypeSupported(t)) || '';
}

function setStatus(text, live = false) {
    const el = $('status');
    el.textContent = text;
    el.classList.toggle('live', live);
}

async function startRecording() {
    if (!navigator.mediaDevices || !window.MediaRecorder) {
        setStatus('This browser does not support audio recording');
        return;
    }

    try {
        stream = await navigator.mediaDevices.getUserMedia({ audio: true });
    } catch (err) {
        setStatus('Microphone permission was denied');
        return;
    }

    const mime = pickMimeType();
    const scheme = location.protocol === 'https:' ? 'wss' : 'ws';
    socket = new WebSocket(`${scheme}://${location.host}/ws/transcribe`);

    socket.onopen = () => {
        socket.send(JSON.stringify({ type: 'config', mime: mime || 'audio/webm', language: $('lang').value }));
        recording = true;
        pending = 0;
        startedAt = Date.now();
        $('startBtn').disabled = true;
        $('stopBtn').disabled = false;
        setStatus('Listening...', true);
        recordClip(mime);
    };

    socket.onmessage = handleServerMessage;

    socket.onerror = () => setStatus('Could not connect to the server');

    socket.onclose = () => {
        recording = false;
        $('startBtn').disabled = false;
        $('stopBtn').disabled = true;
        if (!$('status').textContent.startsWith('Could not')) setStatus('Idle');
    };
}

// MediaRecorder only writes the container header in the first chunk, so instead of slicing one
// long recording we stop and restart it. That way every clip is a complete, playable file.
function recordClip(mime) {
    const parts = [];
    const recorder = new MediaRecorder(stream, mime ? { mimeType: mime } : undefined);
    currentRecorder = recorder;

    recorder.ondataavailable = (e) => {
        if (e.data && e.data.size > 0) parts.push(e.data);
    };

    recorder.onstop = () => {
        if (parts.length && socket && socket.readyState === WebSocket.OPEN) {
            pending++;
            new Blob(parts, { type: recorder.mimeType }).arrayBuffer().then((buf) => socket.send(buf));
        }

        if (recording) {
            recordClip(mime);
        } else {
            stream.getTracks().forEach((t) => t.stop());
            closeWhenDone();
        }
    };

    recorder.start();
    setTimeout(() => {
        if (recorder.state === 'recording') recorder.stop();
    }, SLICE_MS);
}

function stopRecording() {
    recording = false;
    $('stopBtn').disabled = true;
    setStatus('Finishing...');
    if (currentRecorder && currentRecorder.state === 'recording') currentRecorder.stop();
}

function closeWhenDone() {
    if (!recording && pending === 0 && socket && socket.readyState === WebSocket.OPEN) {
        socket.close();
    }
}

function handleServerMessage(event) {
    pending = Math.max(0, pending - 1);
    const msg = JSON.parse(event.data);

    if (msg.type === 'transcript' && msg.text) {
        const box = $('live');
        box.value = (box.value ? box.value + ' ' : '') + msg.text;
        box.scrollTop = box.scrollHeight;
    } else if (msg.type === 'error') {
        setStatus(msg.message, recording);
    }
    closeWhenDone();
}

async function saveRecording() {
    const content = $('live').value.trim();
    if (!content) {
        setStatus('Nothing to save yet');
        return;
    }

    const stamp = new Date().toLocaleString();
    const payload = {
        title: $('saveTitle').value.trim() || `Recording ${stamp}`,
        content,
        language: $('lang').value,
        durationSeconds: startedAt ? Math.round((Date.now() - startedAt) / 1000) : null,
    };

    const res = await fetch(API, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
    });

    if (res.ok) {
        $('live').value = '';
        $('saveTitle').value = '';
        setStatus('Saved');
        state.page = 0;
        loadHistory();
    } else {
        setStatus('Save failed');
    }
}

// ---------- history dashboard ----------

const state = { page: 0, size: 8, q: '', last: true, editingId: null };

function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text == null ? '' : text;
    return div.innerHTML;
}

function shorten(text, max = 140) {
    return text.length > max ? text.slice(0, max) + '…' : text;
}

async function loadHistory() {
    const params = new URLSearchParams({ page: state.page, size: state.size });
    if (state.q) params.set('q', state.q);

    const res = await fetch(`${API}?${params}`);
    const data = await res.json();

    const body = $('rows');
    if (!data.content.length) {
        body.innerHTML = '<tr><td colspan="5" class="empty">No transcriptions yet</td></tr>';
    } else {
        body.innerHTML = data.content.map((t) => `
            <tr>
                <td>${escapeHtml(t.title)}</td>
                <td class="text">${escapeHtml(shorten(t.content))}</td>
                <td>${escapeHtml(t.language)}</td>
                <td>${new Date(t.createdAt).toLocaleString()}</td>
                <td class="actions">
                    <button class="btn small" data-edit="${t.id}">Edit</button>
                    <button class="btn small danger" data-delete="${t.id}">Delete</button>
                </td>
            </tr>`).join('');
    }

    const { number, totalPages, totalElements } = data.page;
    state.last = number + 1 >= totalPages;
    $('pageInfo').textContent = `Page ${totalPages === 0 ? 0 : number + 1} of ${totalPages} · ${totalElements} total`;
    $('prevBtn').disabled = number === 0;
    $('nextBtn').disabled = state.last;
}

function openEditor(record) {
    state.editingId = record ? record.id : null;
    $('editorTitle').textContent = record ? 'Edit transcription' : 'New transcription';
    $('fTitle').value = record ? record.title : '';
    $('fLang').value = record ? (record.language || 'auto') : 'auto';
    $('fContent').value = record ? record.content : '';
    $('formError').textContent = '';
    $('editor').showModal();
}

async function submitEditor(event) {
    event.preventDefault();

    const payload = {
        title: $('fTitle').value.trim(),
        content: $('fContent').value.trim(),
        language: $('fLang').value,
    };

    const editing = state.editingId !== null;
    const res = await fetch(editing ? `${API}/${state.editingId}` : API, {
        method: editing ? 'PUT' : 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
    });

    if (res.ok) {
        $('editor').close();
        loadHistory();
    } else {
        const err = await res.json().catch(() => ({}));
        const first = err.fields ? Object.values(err.fields)[0] : err.error;
        $('formError').textContent = first || 'Something went wrong';
    }
}

async function handleTableClick(event) {
    const editId = event.target.dataset.edit;
    const deleteId = event.target.dataset.delete;

    if (editId) {
        const res = await fetch(`${API}/${editId}`);
        if (res.ok) openEditor(await res.json());
    }

    if (deleteId && confirm('Delete this transcription?')) {
        await fetch(`${API}/${deleteId}`, { method: 'DELETE' });
        // step back a page if we just removed the last row on it
        if ($('rows').children.length === 1 && state.page > 0) state.page--;
        loadHistory();
    }
}

// ---------- wiring ----------

let searchTimer;
$('search').addEventListener('input', (e) => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(() => {
        state.q = e.target.value.trim();
        state.page = 0;
        loadHistory();
    }, 300);
});

$('startBtn').addEventListener('click', startRecording);
$('stopBtn').addEventListener('click', stopRecording);
$('saveBtn').addEventListener('click', saveRecording);
$('clearBtn').addEventListener('click', () => { $('live').value = ''; });
$('newBtn').addEventListener('click', () => openEditor(null));
$('cancelBtn').addEventListener('click', () => $('editor').close());
$('editForm').addEventListener('submit', submitEditor);
$('rows').addEventListener('click', handleTableClick);
$('prevBtn').addEventListener('click', () => { state.page--; loadHistory(); });
$('nextBtn').addEventListener('click', () => { state.page++; loadHistory(); });

loadHistory();
