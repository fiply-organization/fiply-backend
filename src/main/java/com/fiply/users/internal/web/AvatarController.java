package com.fiply.users.internal.web;

import com.fiply.users.internal.AvatarCatalog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "Avatars", description = "The pictures a player can choose from.")
@RestController
@RequestMapping("/api/avatars")
@SecurityRequirements
class AvatarController {

    @Operation(summary = "Avatars a player can pick",
            description = "A fixed set rather than an upload, so nothing here needs storing, resizing "
                    + "or moderating. Public: the same list for everybody, and it says nothing about "
                    + "who asked. Send the id back to PUT /api/me/account/avatar")
    @GetMapping
    List<AvatarCatalog.Avatar> avatars() {
        return AvatarCatalog.all();
    }
}
