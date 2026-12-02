package com.tidemall.__PKG__.app;

import com.tidemall.__PKG__.api.__TYPE__Api;
import com.tidemall.__PKG__.domain.__TYPE__Repository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class __TYPE__ApplicationService implements __TYPE__Api {

    private final __TYPE__Repository repository;

    public __TYPE__ApplicationService(__TYPE__Repository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional(readOnly = true)
    public __TYPE__View get(UUID id) {
        return repository.findById(id)
                .map(e -> new __TYPE__View(e.getId(), e.getName(), e.getPriceMinor(), "USDT"))
                .orElseThrow(() -> new IllegalArgumentException("not found: " + id));
    }
}
