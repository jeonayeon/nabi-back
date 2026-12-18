package com.nabi.util;

public final class LevelTestSubjectCode {

    private LevelTestSubjectCode() {
    }

    // 프론트 및 AI 과목 코드 → DB 과목 코드
    public static String toDb(String code) {

        if ("KOR".equals(code)) {
            return "KOREAN";
        }

        if ("ENG".equals(code)) {
            return "ENGLISH";
        }

        return code;
    }

    // DB 과목 코드 → 프론트 및 AI 과목 코드
    public static String toApi(String code) {

        if ("KOREAN".equals(code)) {
            return "KOR";
        }

        if ("ENGLISH".equals(code)) {
            return "ENG";
        }

        return code;
    }
}