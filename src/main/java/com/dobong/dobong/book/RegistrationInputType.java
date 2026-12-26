package com.dobong.dobong.book;

/** 도서 등록 때 등록번호를 넣은 방식 */
public enum RegistrationInputType {
    /** 촬영으로 입력 (카메라로 번호를 읽어 자동 입력) */
    PHOTO,

    /** 직접 입력 (키보드로 입력) */
    MANUAL
}