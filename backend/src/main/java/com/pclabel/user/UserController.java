package com.pclabel.user;

import com.pclabel.common.PageResult;
import com.pclabel.common.R;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public R<PageResult<UserVo>> list(@RequestParam(defaultValue = "1") int page,
                                      @RequestParam(defaultValue = "20") int size,
                                      @RequestParam(required = false) String keyword) {
        return R.ok(userService.list(page, size, keyword));
    }

    @GetMapping("/options")
    public R<List<UserVo>> options() {
        return R.ok(userService.options());
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public R<UserVo> create(@Valid @RequestBody CreateUserRequest req) {
        return R.ok(userService.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public R<UserVo> update(@PathVariable String id, @RequestBody UpdateUserRequest req) {
        return R.ok(userService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public R<Void> disable(@PathVariable String id) {
        userService.disable(id);
        return R.ok();
    }
}
