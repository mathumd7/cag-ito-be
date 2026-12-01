package com.company.vendordoc.common.exception;

/**
 * Thrown when file validation, storage, or retrieval fails.
 */
public class FileStorageException extends BaseException {

    public FileStorageException(String message) {
        super(ErrorCode.FILE_STORAGE_ERROR, message);
    }

    public FileStorageException(ErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public FileStorageException(String message, Throwable cause) {
        super(ErrorCode.FILE_STORAGE_ERROR, message, cause);
    }

    public FileStorageException(ErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }
}
