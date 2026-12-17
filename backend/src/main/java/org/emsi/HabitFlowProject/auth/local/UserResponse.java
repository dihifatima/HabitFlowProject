package org.emsi.HabitFlowProject.auth.local;


import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class UserResponse {
    private Long id;
    private String email;
    private String fullName;
    private List<String> roles;
}