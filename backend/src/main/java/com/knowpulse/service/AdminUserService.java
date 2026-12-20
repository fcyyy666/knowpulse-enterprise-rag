package com.knowpulse.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.dto.CreateUserRequest;
import com.knowpulse.dto.UserInfoVO;

public interface AdminUserService {

    IPage<UserInfoVO> pageUsers(long pageNum, long pageSize, String keyword, String department);

    UserInfoVO createUser(CreateUserRequest request, Long operatorId);

    void resetPassword(Long targetUserId, String newPassword, Long operatorId);

    void updateStatus(Long targetUserId, Integer status, Long operatorId);

    void updateDepartment(Long targetUserId, String department, Long operatorId);

    void updateRole(Long targetUserId, String role, String department, Long operatorId);

    void updateJobTitle(Long targetUserId, String jobTitle, Long operatorId);
}
