package com.knowpulse.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.dto.UserInfoVO;

public interface AdminUserService {

    IPage<UserInfoVO> pageUsers(long pageNum, long pageSize, String keyword, String department);

    void updateStatus(Long targetUserId, Integer status, Long operatorId);

    void updateDepartment(Long targetUserId, String department, Long operatorId);
}
