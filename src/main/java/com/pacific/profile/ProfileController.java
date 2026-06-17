package com.pacific.profile;

import com.pacific.common.CurrentUser;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/profile")
public class ProfileController {

    private final ProfileService service;

    public ProfileController(ProfileService service) { this.service = service; }

    @GetMapping("/me")
    public Profile me() { return service.get(CurrentUser.id()); }

    @PatchMapping("/me")
    public Profile update(@RequestBody Profile patch) {
        return service.update(CurrentUser.id(), patch);
    }
}
