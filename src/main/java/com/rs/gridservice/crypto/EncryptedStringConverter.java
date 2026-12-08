package com.rs.gridservice.crypto;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Bir String sutununu AES-GCM ile sifreli saklar (bkz. DataEncryption); okurken eski duz metni de kabul eder. */
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        return DataEncryption.encryptForStorage(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        return DataEncryption.decrypt(dbData);
    }
}
