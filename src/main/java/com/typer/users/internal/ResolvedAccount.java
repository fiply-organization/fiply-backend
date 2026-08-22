package com.typer.users.internal;

import com.typer.users.internal.domain.User;

record ResolvedAccount(User user, boolean created) {
}
