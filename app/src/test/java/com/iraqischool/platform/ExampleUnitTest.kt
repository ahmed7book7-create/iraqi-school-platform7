package com.iraqischool.platform

import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {
  @Test
  fun applicationId_matchesApprovedNamespace() {
    assertEquals("com.iraqischool.platform", BuildConfig.APPLICATION_ID)
  }
}
