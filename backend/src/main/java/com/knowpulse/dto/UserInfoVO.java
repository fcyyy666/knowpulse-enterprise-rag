package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserInfoVO {
    private Long id;
    private String employeeNo;
    private String username;
    private String nickname;
    private String jobTitle;
    private String email;
    private String role;
    private String department;
    private Integer status;
    private LocalDateTime createdAt;
}
