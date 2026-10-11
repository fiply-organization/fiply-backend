package com.fiply.users.internal;

import com.fiply.users.internal.domain.User;

record ResolvedAccount(User user, boolean created) {
}
