package com.adam.shortener.service;

import com.adam.shortener.model.UrlMapping;
import com.adam.shortener.repo.UrlRepository;
import java.time.Clock;
import java.util.regex.Pattern;

public class UrlService {

    public static final int DEFAULT_MAX_ATTEMPTS = 5;

    private static final Pattern CODE_FORMAT = Pattern.compile("[0-9a-zA-Z]{1,32}");

    private final UrlRepository repository;
    private final CodeGenerator codeGenerator;
    private final UrlValidator urlValidator;
    private final Clock clock;
    private final int maxAttempts;

    public UrlService(UrlRepository repository) {
        this(repository, new CodeGenerator(), new UrlValidator(), Clock.systemUTC(), DEFAULT_MAX_ATTEMPTS);
    }

    public UrlService(UrlRepository repository, CodeGenerator codeGenerator, UrlValidator urlValidator,
                      Clock clock, int maxAttempts) {
        if (repository == null || codeGenerator == null || urlValidator == null || clock == null) {
            throw new IllegalArgumentException("dependencies must not be null");
        }
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("maxAttempts must be at least 1, was " + maxAttempts);
        }
        this.repository = repository;
        this.codeGenerator = codeGenerator;
        this.urlValidator = urlValidator;
        this.clock = clock;
        this.maxAttempts = maxAttempts;
    }

    public UrlMapping shorten(String url) {
        if (!urlValidator.isValid(url)) {
            throw new InvalidUrlException(url);
        }
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            UrlMapping mapping = new UrlMapping(codeGenerator.generate(), url, clock.instant());
            if (repository.saveIfAbsent(mapping)) {
                return mapping;
            }
        }
        throw new CodeGenerationException(maxAttempts);
    }

    public String resolve(String code) {
        requireWellFormed(code);
        return repository.incrementClicks(code)
                .map(UrlMapping::getOriginalUrl)
                .orElseThrow(() -> new UrlNotFoundException(code));
    }

    public UrlMapping stats(String code) {
        requireWellFormed(code);
        return repository.findByCode(code)
                .orElseThrow(() -> new UrlNotFoundException(code));
    }

    private static void requireWellFormed(String code) {
        if (code == null || !CODE_FORMAT.matcher(code).matches()) {
            throw new UrlNotFoundException(code);
        }
    }
}
