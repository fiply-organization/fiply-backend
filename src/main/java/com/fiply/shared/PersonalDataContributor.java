package com.fiply.shared;

import java.util.UUID;

public interface PersonalDataContributor {

    PersonalDataSection exportFor(UUID userId);

    record PersonalDataSection(String name, Object data) {
    }
}
