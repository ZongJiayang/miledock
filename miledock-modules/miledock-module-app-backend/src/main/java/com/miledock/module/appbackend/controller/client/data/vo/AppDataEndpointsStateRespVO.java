package com.miledock.module.appbackend.controller.client.data.vo;

/** 应用接口总开关与各状态接口计数，publishedNow 为本次一键发布实际发布的接口数。 */
public record AppDataEndpointsStateRespVO(
        boolean endpointsEnabled,
        int publishedCount,
        int draftCount,
        int disabledCount,
        int totalCount,
        int publishedNow) {}
