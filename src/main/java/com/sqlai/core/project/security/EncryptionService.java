package com.sqlai.core.project.security;

public interface EncryptionService {
    String encrypt(String plainText);
    String decrypt(String cipherText);
}
