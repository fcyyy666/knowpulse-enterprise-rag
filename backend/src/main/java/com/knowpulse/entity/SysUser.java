package com.knowpulse.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_user")
public class SysUser {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String employeeNo;
    private String username;
    private String passwordHash;
    private String nickname;
    private String jobTitle;
    private String email;
    private String role;
    private String department;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
