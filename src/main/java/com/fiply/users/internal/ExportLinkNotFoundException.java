package com.fiply.users.internal;

public class ExportLinkNotFoundException extends RuntimeException {

    public ExportLinkNotFoundException() {
        super("This export link has expired or was never issued, ask for a new one in the app");
    }
}
