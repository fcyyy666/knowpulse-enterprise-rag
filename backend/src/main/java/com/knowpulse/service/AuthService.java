package com.knowpulse.service;

import com.knowpulse.dto.AuthResponse;
import com.knowpulse.dto.LoginRequest;
import com.knowpulse.dto.RegisterRequest;
import com.knowpulse.dto.UserInfoVO;
import jakarta.servlet.http.HttpServletRequest;

public interface AuthService {

    AuthResponse login(LoginRequest request, HttpServletRequest httpRequest);

    AuthResponse register(RegisterRequest request, HttpServletRequest httpRequest);

    void logout(HttpServletRequest httpRequest);

    UserInfoVO getCurrentUser(Long userId);
}
