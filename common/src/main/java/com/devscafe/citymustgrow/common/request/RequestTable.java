package com.devscafe.citymustgrow.common.request;

import com.devscafe.citymustgrow.core.request.RequestRules;

/** The request rules built from the loaded data packs; replaced as a whole on every (re)load. */
public final class RequestTable {

    private volatile RequestRules rules = RequestRules.defaults();

    public RequestRules rules() {
        return rules;
    }

    public void update(RequestRules loaded) {
        rules = loaded;
    }
}
