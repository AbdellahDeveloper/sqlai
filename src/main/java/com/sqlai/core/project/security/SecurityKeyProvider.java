package com.sqlai.core.project.security;

import javax.crypto.SecretKey;

public interface SecurityKeyProvider {
    SecretKey getKey();
}
