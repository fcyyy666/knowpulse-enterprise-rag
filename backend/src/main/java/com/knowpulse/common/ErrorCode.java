package com.knowpulse.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum ErrorCode {
    SUCCESS(200, "操作成功"),
    BAD_REQUEST(400, "请求参数错误"),
    UNAUTHORIZED(401, "未登录或登录已过期"),
    FORBIDDEN(403, "权限不足，禁止访问"),
    NOT_FOUND(404, "资源不存在"),
    CONFLICT(409, "资源已存在"),
    INTERNAL_ERROR(500, "服务器内部错误"),

    USERNAME_OR_PASSWORD_ERROR(1001, "用户名或密码错误"),
    USER_DISABLED(1002, "账号已被禁用，请联系管理员"),
    USERNAME_EXISTS(1003, "用户名已被注册"),
    CANNOT_DISABLE_SELF(1004, "不能禁用当前登录的管理员账号"),
    USER_NOT_FOUND(1005, "用户不存在"),
    CAPTCHA_INVALID(1006, "图形验证码错误或已过期"),
    ACCOUNT_LOCKED(1007, "连续密码错误过多，账号已临时锁定"),
    OLD_PASSWORD_ERROR(1008, "原密码不正确"),

    STORAGE_ERROR(2001, "文件存储服务异常"),

    KB_NOT_FOUND(3001, "知识库不存在"),
    KB_NAME_EXISTS(3002, "知识库名称已存在"),
    DOC_NOT_FOUND(3003, "文档不存在"),
    UNSUPPORTED_FILE_TYPE(3004, "仅支持 PDF、Word(.docx)、Markdown(.md)、TXT 格式文件"),
    EMPTY_FILE(3005, "上传文件不能为空"),
    KB_ACCESS_DENIED(3006, "无权访问该知识库"),

    SESSION_NOT_FOUND(4001, "对话会话不存在"),
    MESSAGE_NOT_FOUND(4002, "对话消息不存在"),
    INVALID_RATING(4003, "评价分值仅支持 1（点赞）或 -1（点踩）"),
    LLM_API_KEY_MISSING(4004, "未配置有效的 DeepSeek API Key，请在 .env 中配置 DEEPSEEK_API_KEY 后重启后端"),

    RATE_LIMIT_EXCEEDED(4290, "提问过于频繁，请稍后再试");

    private final int code;
    private final String message;
}
