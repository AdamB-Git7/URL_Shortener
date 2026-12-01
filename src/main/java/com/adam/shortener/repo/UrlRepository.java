package com.adam.shortener.repo;

import com.adam.shortener.model.UrlMapping;
import java.util.Optional;

public interface UrlRepository {

    boolean saveIfAbsent(UrlMapping mapping);

    Optional<UrlMapping> findByCode(String code);

    Optional<UrlMapping> incrementClicks(String code);
}
