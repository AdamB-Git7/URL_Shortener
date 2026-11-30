package com.adam.shortener.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CodeGeneratorTest {

    private static final int SAMPLES = 20_000;

    @Test
    void alphabetHas62DistinctCharacters() {
        Set<Character> chars = new HashSet<>();
        for (char c : CodeGenerator.ALPHABET.toCharArray()) {
            chars.add(c);
        }
        assertEquals(62, CodeGenerator.ALPHABET.length());
        assertEquals(62, chars.size());
    }

    @Test
    void defaultGeneratorMakesSevenCharacterCodes() {
        CodeGenerator generator = new CodeGenerator();

        assertEquals(7, generator.length());
        for (int i = 0; i < 1_000; i++) {
            assertEquals(7, generator.generate().length());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 6, 7, 12})
    void codeLengthMatchesConfiguredLength(int length) {
        CodeGenerator generator = new CodeGenerator(new Random(1), length);

        for (int i = 0; i < 1_000; i++) {
            assertEquals(length, generator.generate().length());
        }
    }

    @Test
    void codesOnlyUseBase62Characters() {
        CodeGenerator generator = new CodeGenerator(new Random(2), 7);

        for (int i = 0; i < SAMPLES; i++) {
            String code = generator.generate();
            assertTrue(code.matches("[0-9a-zA-Z]{7}"), () -> "not base62: " + code);
        }
    }

    @Test
    void everyAlphabetCharacterEventuallyAppears() {
        CodeGenerator generator = new CodeGenerator(new Random(3), 7);
        Set<Character> seen = new HashSet<>();

        for (int i = 0; i < SAMPLES; i++) {
            for (char c : generator.generate().toCharArray()) {
                seen.add(c);
            }
        }

        assertEquals(62, seen.size());
    }

    @Test
    void codesAreUniqueAcrossManySamples() {
        CodeGenerator generator = new CodeGenerator(new Random(4), 7);
        Set<String> codes = new HashSet<>();

        for (int i = 0; i < SAMPLES; i++) {
            codes.add(generator.generate());
        }

        assertEquals(SAMPLES, codes.size());
    }

    @Test
    void sameSeedGivesSameCodes() {
        CodeGenerator first = new CodeGenerator(new Random(42), 7);
        CodeGenerator second = new CodeGenerator(new Random(42), 7);

        for (int i = 0; i < 100; i++) {
            assertEquals(first.generate(), second.generate());
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1, -7})
    void rejectsLengthBelowOne(int length) {
        assertThrows(IllegalArgumentException.class, () -> new CodeGenerator(new Random(), length));
    }

    @Test
    void rejectsNullRandom() {
        assertThrows(IllegalArgumentException.class, () -> new CodeGenerator(null, 7));
    }
}
