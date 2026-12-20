package com.knowpulse.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class KbBaseRequest {

    @NotBlank(message = "知识库名称不能为空")
    @Size(max = 100, message = "知识库名称不能超过 100 字符")
    private String name;

    @Size(max = 500, message = "知识库描述不能超过 500 字符")
    private String description;

    @Size(max = 32, message = "图标标识过长")
    private String icon;

    private String visibility;

    private List<String> allowedDepartments;
}
