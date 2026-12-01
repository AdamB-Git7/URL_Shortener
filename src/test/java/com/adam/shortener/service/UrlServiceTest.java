package com.adam.shortener.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.adam.shortener.model.UrlMapping;
import com.adam.shortener.repo.UrlRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UrlServiceTest {

    private static final Instant NOW = Instant.parse("2026-11-30T12:00:00Z");
    private static final String URL = "https://example.com/some/long/path";

    @Mock
    private UrlRepository repository;

    @Mock
    private CodeGenerator codeGenerator;

    private UrlService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        service = new UrlService(repository, codeGenerator, new UrlValidator(), clock, 5);
    }

    @Test
    void shortenSavesAndReturnsNewMapping() {
        when(codeGenerator.generate()).thenReturn("aB3x9Kp");
        when(repository.saveIfAbsent(any())).thenReturn(true);

        UrlMapping result = service.shorten(URL);

        ArgumentCaptor<UrlMapping> saved = ArgumentCaptor.forClass(UrlMapping.class);
        verify(repository).saveIfAbsent(saved.capture());
        assertEquals(new UrlMapping("aB3x9Kp", URL, NOW), saved.getValue());
        assertEquals(0, saved.getValue().getClicks());
        assertSame(saved.getValue(), result);
    }

    @Test
    void shortenRetriesWithNewCodeWhenCodeIsTaken() {
        when(codeGenerator.generate()).thenReturn("taken01", "taken02", "free003");
        when(repository.saveIfAbsent(any())).thenReturn(false, false, true);

        UrlMapping result = service.shorten(URL);

        assertEquals("free003", result.getCode());
        ArgumentCaptor<UrlMapping> saved = ArgumentCaptor.forClass(UrlMapping.class);
        verify(repository, times(3)).saveIfAbsent(saved.capture());
        assertEquals(List.of("taken01", "taken02", "free003"),
                saved.getAllValues().stream().map(UrlMapping::getCode).toList());
    }

    @Test
    void shortenSucceedsOnLastAllowedAttempt() {
        when(codeGenerator.generate()).thenReturn("c1", "c2", "c3", "c4", "c5");
        when(repository.saveIfAbsent(any())).thenReturn(false, false, false, false, true);

        UrlMapping result = service.shorten(URL);

        assertEquals("c5", result.getCode());
        verify(repository, times(5)).saveIfAbsent(any());
    }

    @Test
    @Timeout(value = 5, unit = TimeUnit.SECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    void shortenGivesUpAfterMaxAttempts() {
        when(codeGenerator.generate()).thenReturn("taken01");
        when(repository.saveIfAbsent(any())).thenReturn(false);

        assertThrows(CodeGenerationException.class, () -> service.shorten(URL));

        verify(repository, times(5)).saveIfAbsent(any());
        verify(codeGenerator, times(5)).generate();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"example.com", "ftp://example.com", "javascript:alert(1)"})
    void shortenRejectsInvalidUrlWithoutTouchingRepository(String url) {
        assertThrows(InvalidUrlException.class, () -> service.shorten(url));

        verifyNoInteractions(repository, codeGenerator);
    }

    @Test
    void resolveReturnsOriginalUrlAndCountsTheClick() {
        UrlMapping mapping = new UrlMapping("aB3x9Kp", URL, NOW);
        mapping.setClicks(1);
        when(repository.incrementClicks("aB3x9Kp")).thenReturn(Optional.of(mapping));

        String result = service.resolve("aB3x9Kp");

        assertEquals(URL, result);
        verify(repository).incrementClicks("aB3x9Kp");
        verify(repository, never()).findByCode(any());
    }

    @Test
    void resolveThrowsWhenCodeDoesNotExist() {
        when(repository.incrementClicks("missing")).thenReturn(Optional.empty());

        assertThrows(UrlNotFoundException.class, () -> service.resolve("missing"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"bad code", "favicon.ico", "a/b", "abc-def", "123456789012345678901234567890123"})
    void resolveRejectsMalformedCodeWithoutTouchingRepository(String code) {
        assertThrows(UrlNotFoundException.class, () -> service.resolve(code));

        verifyNoInteractions(repository);
    }

    @Test
    void resolveAcceptsCodeAtMaxLength() {
        String code = "a".repeat(32);
        when(repository.incrementClicks(code)).thenReturn(Optional.of(new UrlMapping(code, URL, NOW)));

        assertEquals(URL, service.resolve(code));
    }

    @Test
    void statsReturnsMappingWithoutCountingAClick() {
        UrlMapping mapping = new UrlMapping("aB3x9Kp", URL, NOW);
        mapping.setClicks(42);
        when(repository.findByCode("aB3x9Kp")).thenReturn(Optional.of(mapping));

        UrlMapping result = service.stats("aB3x9Kp");

        assertSame(mapping, result);
        assertEquals(42, result.getClicks());
        verify(repository, never()).incrementClicks(any());
    }

    @Test
    void statsThrowsWhenCodeDoesNotExist() {
        when(repository.findByCode("missing")).thenReturn(Optional.empty());

        assertThrows(UrlNotFoundException.class, () -> service.stats("missing"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"bad code", "stats/abc"})
    void statsRejectsMalformedCodeWithoutTouchingRepository(String code) {
        assertThrows(UrlNotFoundException.class, () -> service.stats(code));

        verifyNoInteractions(repository);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void constructorRejectsMaxAttemptsBelowOne(int maxAttempts) {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

        assertThrows(IllegalArgumentException.class,
                () -> new UrlService(repository, codeGenerator, new UrlValidator(), clock, maxAttempts));
    }

    @Test
    void constructorRejectsNullDependencies() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        UrlValidator validator = new UrlValidator();

        assertThrows(IllegalArgumentException.class, () -> new UrlService(null));
        assertThrows(IllegalArgumentException.class,
                () -> new UrlService(repository, null, validator, clock, 5));
        assertThrows(IllegalArgumentException.class,
                () -> new UrlService(repository, codeGenerator, null, clock, 5));
        assertThrows(IllegalArgumentException.class,
                () -> new UrlService(repository, codeGenerator, validator, null, 5));
    }

    @Test
    void invalidUrlMessageIsTruncatedForLongInput() {
        String longUrl = "https://example.com/" + "a".repeat(5_000);

        InvalidUrlException error = assertThrows(InvalidUrlException.class, () -> service.shorten(longUrl));

        assertTrue(error.getMessage().length() < 300);
    }
}
