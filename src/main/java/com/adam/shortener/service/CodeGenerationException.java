package com.adam.shortener.service;

public class CodeGenerationException extends RuntimeException {

    public CodeGenerationException(int attempts) {
        super("Could not find a free short code after " + attempts + " attempts");
    }
}
