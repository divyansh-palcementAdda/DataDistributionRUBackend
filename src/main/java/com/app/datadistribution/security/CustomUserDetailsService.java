package com.app.datadistribution.security;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.app.datadistribution.entity.DataCenterUserPermission;
import com.app.datadistribution.entity.Permission;
import com.app.datadistribution.entity.Role;
import com.app.datadistribution.entity.User;
import com.app.datadistribution.repository.DataCenterUserPermissionRepository;
import com.app.datadistribution.repository.UserRepository;
import com.app.datadistribution.service.interfaces.IRoleService;
import java.util.LinkedHashSet;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final IRoleService roleService;

    @Autowired(required = false)
    private DataCenterUserPermissionRepository dataCenterUserPermissionRepository;

    public void setDataCenterUserPermissionRepository(DataCenterUserPermissionRepository repo) {
        this.dataCenterUserPermissionRepository = repo;
    }

    @Transactional(readOnly = true)
    public UserDetails loadUserById(UUID id) throws UsernameNotFoundException {
        User user = userRepository.findById(id)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> {
                    log.error("User not found with id: {}", id);
                    return new UsernameNotFoundException("User not found with id: " + id);
                });

        log.debug("User found with id: {}", id);
        return buildUserDetails(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String usernameOrEmail) throws UsernameNotFoundException {
        User user = userRepository.findByEmailIgnoreCaseOrUsernameIgnoreCase(usernameOrEmail, usernameOrEmail)
                .orElseThrow(() -> {
                    log.error("User not found with username/email: {}", usernameOrEmail);
                    return new UsernameNotFoundException("User not found with identifier: " + usernameOrEmail);
                });

        log.debug("User found with username/email: {}", usernameOrEmail);
        return buildUserDetails(user);
    }

    private UserDetails buildUserDetails(User user) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        Set<String> permissionNames = new LinkedHashSet<>();

        if (user.getRoles() != null) {
            for (Role role : user.getRoles()) {
                if (role.isActive() && !role.isDeleted()) {
                    String roleName = role.getName().toUpperCase();
                    if (!roleName.startsWith("ROLE_")) {
                        roleName = "ROLE_" + roleName;
                    }
                    authorities.add(new SimpleGrantedAuthority(roleName));

                    if (role.getPermissions() != null) {
                        for (Permission permission : role.getPermissions()) {
                            if (permission.isActive() && !permission.isDeleted()) {
                                permissionNames.add(permission.getName().toUpperCase());
                            }
                        }
                    }
                }
            }
        }

        if (dataCenterUserPermissionRepository != null && user.getId() != null) {
            List<DataCenterUserPermission> overrides = dataCenterUserPermissionRepository
                    .findByUserIdAndIsDeletedFalse(user.getId());
            if (overrides != null) {
                for (DataCenterUserPermission ov : overrides) {
                    if (ov.getPermissionName() == null || ov.getPermissionName().isBlank()) continue;
                    String permName = ov.getPermissionName().trim().toUpperCase();
                    if ("REVOKE".equalsIgnoreCase(ov.getGrantType())) {
                        permissionNames.remove(permName);
                    } else if ("GRANT".equalsIgnoreCase(ov.getGrantType())) {
                        permissionNames.add(permName);
                    }
                }
            }
        }

        for (String permName : permissionNames) {
            authorities.add(new SimpleGrantedAuthority(permName));
        }

        return new UserDetailsImpl(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getPassword(),
                authorities,
                user.isActive(),
                user.isLocked(),
                user.isEmailVerified(),
                user.getTokenVersion()
        );
    }
}
