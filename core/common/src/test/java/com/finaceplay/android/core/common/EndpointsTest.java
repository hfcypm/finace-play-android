package com.finaceplay.android.core.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;

/** 端点常量必须与目录登记逐条一致：常量是生成物，目录是真值源，漂移时此处先红。 */
public class EndpointsTest {

    @Test
    public void everyCatalogPathHasConstant() throws Exception {
        Set<String> constants = new HashSet<>();
        for (Field f : Endpoints.class.getFields()) {
            if (f.getType() == String.class) constants.add((String) f.get(null));
        }
        assertEquals(EndpointCatalog.BY_PATH.keySet(), constants);
        assertEquals(130, constants.size());
    }

    @Test
    public void knownPathsResolve() {
        assertEquals("/api/fund/profile/detail", Endpoints.API_FUND_PROFILE_DETAIL);
        assertTrue(EndpointCatalog.BY_PATH.containsKey(Endpoints.API_A_SHARE_PRICES_SNAPSHOT));
    }
}
