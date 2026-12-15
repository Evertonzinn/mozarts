package br.com.mozarts.identity;

import java.util.List;
import java.util.stream.Stream;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** Single source of role-to-authority mapping. Business permissions are not granted until implemented. */
public final class ModulePermissions {
    private ModulePermissions() {}
    public static List<String> forRole(String role) {
        return switch(role) {
            case "ADMIN" -> List.of("workspace:read","profile:manage","notification:read","notification:manage",
                "dashboard:read","iam:read","iam:manage","settings:read","settings:manage","audit:read","crm:read","crm:manage","crm:assign","crm:convert","clients:manage","projects:read","projects:manage","tasks:work","deliverables:review","commercial:manage","finance:manage");
            case "STAFF" -> List.of("workspace:read","profile:manage","notification:read","notification:manage","crm:read","crm:manage","projects:read","tasks:work");
            default -> List.of();
        };
    }
    public static List<SimpleGrantedAuthority> authorities(String role) {
        if(forRole(role).isEmpty()) return List.of();
        return Stream.concat(Stream.of("ROLE_"+role),forRole(role).stream()).map(SimpleGrantedAuthority::new).toList();
    }
}
