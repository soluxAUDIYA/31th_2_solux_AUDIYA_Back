package com.solux31th.audiya.domain.route.entity;

// 사용자가 저장한 장소 유형. HOME, WORK는 사용자당 1개, ETC는 여러 개 저장할 수 있다
public enum PlaceType {
    HOME,
    WORK,
    ETC;

    public boolean isSingle() {
        return this != ETC;
    }
}
