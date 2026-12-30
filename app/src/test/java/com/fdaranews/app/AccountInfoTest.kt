package com.fdaranews.app

import org.junit.Assert.*
import org.junit.Test

class AccountInfoTest {
    @Test fun initialsMapping() {
        assertEquals("HP", AccountInfo.initials(" Himanshu  Parate ", null))
        assertEquals("A", AccountInfo.initials("asha", "other@example.com"))
        assertEquals("JD", AccountInfo.initials("", "john.doe@example.com"))
        assertEquals("?", AccountInfo.initials(null, null))
    }

    @Test fun roleAndStatusMapping() {
        assertEquals("Admin", AccountInfo.roleLabel("viewer", true))
        assertEquals("Editor", AccountInfo.roleLabel("editor", false))
        assertEquals("Viewer", AccountInfo.roleLabel("viewer", false))
        assertEquals("Viewer", AccountInfo.roleLabel("user", false))
        assertEquals("Approved", AccountInfo.statusLabel("approved", false))
        assertEquals("Approved", AccountInfo.statusLabel(null, true))
        assertEquals("Pending", AccountInfo.statusLabel(null, false))
        assertEquals("Blocked", AccountInfo.statusLabel("blocked", false))
    }

    @Test fun validation() {
        assertNotNull(AccountInfo.validateName("  "))
        assertNull(AccountInfo.validateName("Asha"))
        assertNotNull(AccountInfo.validatePassword("", "newpass", "newpass"))
        assertNotNull(AccountInfo.validatePassword("oldpass", "123", "123"))
        assertNotNull(AccountInfo.validatePassword("oldpass", "newpass", "different"))
        assertNull(AccountInfo.validatePassword("oldpass", "newpass", "newpass"))
    }
}
