package com.ramia.phone

import org.junit.Assert.assertNull
import org.junit.Test

class PublicUrlPolicyTest {
    @Test fun rejectsNonHttpsUrls() {
        assertNull(PublicUrlPolicy.validateHttpsBlocking("http://example.com"))
    }

    @Test fun rejectsLocalAndPrivateDestinations() {
        assertNull(PublicUrlPolicy.validateHttpsBlocking("https://localhost"))
        assertNull(PublicUrlPolicy.validateHttpsBlocking("https://127.0.0.1/admin"))
        assertNull(PublicUrlPolicy.validateHttpsBlocking("https://192.168.1.1/"))
    }

    @Test fun rejectsCredentialsInUrl() {
        assertNull(PublicUrlPolicy.validateHttpsBlocking("https://user:password@example.com/"))
    }
}
