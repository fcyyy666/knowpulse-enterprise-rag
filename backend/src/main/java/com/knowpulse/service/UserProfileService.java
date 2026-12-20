package com.knowpulse.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.knowpulse.dto.ChangePasswordRequest;
import com.knowpulse.dto.ChatFeedbackVO;
import com.knowpulse.dto.UpdateProfileRequest;
import com.knowpulse.dto.UserInfoVO;
import com.knowpulse.dto.UserStatsVO;

public interface UserProfileService {

    UserStatsVO getStats(Long userId);

    UserInfoVO updateProfile(Long userId, UpdateProfileRequest request);

    void changePassword(Long userId, ChangePasswordRequest request);

    IPage<ChatFeedbackVO> pageMyFeedback(Long userId, long pageNum, long pageSize);
}
