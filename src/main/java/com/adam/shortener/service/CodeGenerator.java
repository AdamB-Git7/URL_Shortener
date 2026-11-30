package com.adam.shortener.service;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;

public class CodeGenerator {

    public static final String ALPHABET =
            "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ";
    public static final int DEFAULT_LENGTH = 7;

    private final RandomGenerator random;
    private final int length;

    public CodeGenerator() {
        this(new SecureRandom(), DEFAULT_LENGTH);
    }

    public CodeGenerator(RandomGenerator random, int length) {
        if (random == null) {
            throw new IllegalArgumentException("random must not be null");
        }
        if (length < 1) {
            throw new IllegalArgumentException("length must be at least 1, was " + length);
        }
        this.random = random;
        this.length = length;
    }

    public String generate() {
        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }

    public int length() {
        return length;
    }
}
