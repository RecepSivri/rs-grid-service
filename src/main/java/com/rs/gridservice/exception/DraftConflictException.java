package com.rs.gridservice.exception;

/** Istek taslagi baska bir sekme/oturum tarafindan degistirilmis (surum uyusmazligi): 409 Conflict. */
public class DraftConflictException extends RuntimeException {

    public DraftConflictException(String message) {
        super(message);
    }
}
