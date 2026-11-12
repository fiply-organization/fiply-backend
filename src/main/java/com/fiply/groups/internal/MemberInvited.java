package com.fiply.groups.internal;

import java.util.UUID;

record MemberInvited(UUID groupId, String groupName, UUID inviteeId, UUID inviterId) {
}
