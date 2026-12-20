package com.knowpulse.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CaptchaVO {
    private String captchaKey;
    private String imageBase64;
    private int expireSeconds;
}
