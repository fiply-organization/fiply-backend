package com.fiply.petitions.internal;

public class CaptchaRejectedException extends RuntimeException {

    public CaptchaRejectedException() {
        super("The anti-bot check failed, reload the page and try again");
    }
}
