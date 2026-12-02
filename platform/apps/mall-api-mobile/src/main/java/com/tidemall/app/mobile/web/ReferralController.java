package com.tidemall.app.mobile.web;

import com.tidemall.common.security.CurrentUser;
import com.tidemall.common.web.ApiResponse;
import com.tidemall.identity.api.ReferralApi;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/app/v1/referral")
public class ReferralController {

    private final ReferralApi referralApi;

    public ReferralController(ReferralApi referralApi) {
        this.referralApi = referralApi;
    }

    @GetMapping
    public ApiResponse<ReferralApi.ReferralView> referral() {
        return ApiResponse.ok(referralApi.referral(CurrentUser.requireId()));
    }
}
