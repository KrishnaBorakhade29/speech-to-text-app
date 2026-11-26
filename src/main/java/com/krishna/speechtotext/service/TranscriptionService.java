package com.krishna.speechtotext.service;

import com.krishna.speechtotext.dto.TranscriptionRequest;
import com.krishna.speechtotext.exception.NotFoundException;
import com.krishna.speechtotext.model.Transcription;
import com.krishna.speechtotext.repository.TranscriptionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TranscriptionService {

    private final TranscriptionRepository repository;

    public TranscriptionService(TranscriptionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public Page<Transcription> list(String query, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (query == null || query.isBlank()) {
            return repository.findAll(pageable);
        }
        String q = query.trim();
        return repository.findByTitleContainingIgnoreCaseOrContentContainingIgnoreCase(q, q, pageable);
    }

    @Transactional(readOnly = true)
    public Transcription get(Long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException(id));
    }

    @Transactional
    public Transcription create(TranscriptionRequest request) {
        Transcription t = new Transcription();
        apply(t, request);
        return repository.save(t);
    }

    @Transactional
    public Transcription update(Long id, TranscriptionRequest request) {
        Transcription t = get(id);
        apply(t, request);
        return repository.save(t);
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new NotFoundException(id);
        }
        repository.deleteById(id);
    }

    private void apply(Transcription t, TranscriptionRequest r) {
        t.setTitle(r.title().trim());
        t.setContent(r.content().trim());
        t.setLanguage(r.language() == null || r.language().isBlank() ? "auto" : r.language());
        t.setDurationSeconds(r.durationSeconds());
    }
}
