package com.fiply.groups.internal;

import java.util.UUID;

record MemberJoined(UUID groupId, String groupName, UUID ownerId, UUID memberId) {
}
