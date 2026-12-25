package com.erpai.integration.ird.port.out;

public interface IrdCryptoPort {
    String encrypt(String plainText);
    String decrypt(String cipherText);
}
