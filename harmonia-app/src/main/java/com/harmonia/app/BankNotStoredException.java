package com.harmonia.app;

/**
 * A bank sent to the device was not acknowledged: the SR did not store it. The usual cause is
 * Memory Protect being on: the SR then shows "Writ Prot Err" and sends nothing back (test T08).
 */
public class BankNotStoredException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public BankNotStoredException(String message, Throwable cause) {
        super(message, cause);
    }
}
