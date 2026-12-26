package com.example

import android.net.Uri
import com.example.data.CustomerAccountSummary
import com.example.wifi.RouterBrand
import com.example.wifi.RouterGatewayHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SelfCareToolsTest {

  @Test
  fun referralCode_derivedFromCustomerOwnUserIdAndNeverHardcoded() {
    val summary =
      CustomerAccountSummary(
        customerName = "Amit Sharma",
        userId = "amit12345",
        mobile = "9876543210",
      )
    assertEquals("OCF-AMIT12", summary.referralCode)
    assertTrue(summary.hasPersonalReferralCode)
    assertEquals(
      "https://oneclickinternetbroadbandservices.com/?ref=OCF-AMIT12",
      summary.referralShareUrl,
    )
  }

  @Test
  fun referralCode_fallsBackToNameThenMobile_andBlankWhenGuest() {
    val byName = CustomerAccountSummary(customerName = "Sneha Patil", userId = "", mobile = "9811112222")
    assertEquals("OCF-SNEHAP", byName.referralCode)

    val byMobile = CustomerAccountSummary(customerName = "", userId = "", mobile = "9876543210")
    assertEquals("OCF-543210", byMobile.referralCode)

    val guest = CustomerAccountSummary()
    assertEquals("", guest.referralCode)
    assertFalse(guest.hasPersonalReferralCode)
    assertEquals("https://oneclickinternetbroadbandservices.com", guest.referralShareUrl)
  }

  @Test
  fun extractReferralCodeFromUri_parsesAndSanitizesRefParam() {
    val validUri = Uri.parse("https://oneclickinternetbroadbandservices.com/?ref=ocf-amit12")
    assertEquals("OCF-AMIT12", CustomerAccountSummary.extractReferralCodeFromUri(validUri))

    val maliciousUri =
      Uri.parse("https://oneclickinternetbroadbandservices.com/?ref=ocf<script>123")
    assertEquals("OCFSCRIPT123", CustomerAccountSummary.extractReferralCodeFromUri(maliciousUri))

    val missingUri = Uri.parse("https://oneclickinternetbroadbandservices.com/")
    assertNull(CustomerAccountSummary.extractReferralCodeFromUri(missingUri))
  }

  @Test
  fun routerGatewayHelper_validatesPrivateRfc1918IpsAndRejectsUnsafeHosts() {
    assertTrue(RouterGatewayHelper.isValidPrivateIpv4Gateway("192.168.1.1"))
    assertTrue(RouterGatewayHelper.isValidPrivateIpv4Gateway("192.168.0.1"))
    assertTrue(RouterGatewayHelper.isValidPrivateIpv4Gateway("10.0.0.1"))
    assertTrue(RouterGatewayHelper.isValidPrivateIpv4Gateway("172.16.0.1"))
    assertTrue(RouterGatewayHelper.isValidPrivateIpv4Gateway("172.31.255.1"))

    assertFalse(RouterGatewayHelper.isValidPrivateIpv4Gateway("8.8.8.8"))
    assertFalse(RouterGatewayHelper.isValidPrivateIpv4Gateway("127.0.0.1"))
    assertFalse(RouterGatewayHelper.isValidPrivateIpv4Gateway("169.254.169.254"))
    assertFalse(RouterGatewayHelper.isValidPrivateIpv4Gateway("172.32.0.1"))
    assertFalse(RouterGatewayHelper.isValidPrivateIpv4Gateway("javascript:alert(1)"))
    assertFalse(RouterGatewayHelper.isValidPrivateIpv4Gateway("192.168.1.01"))
    assertFalse(RouterGatewayHelper.isValidPrivateIpv4Gateway(null))
  }

  @Test
  fun routerNavigationAndSpeedtestAllowlists_blockExternalOrUnsafeSchemes() {
    assertTrue(
      RouterGatewayHelper.isAllowedRouterNavigationUrl(
        url = "http://192.168.1.1/wlan.asp",
        expectedGatewayIp = "192.168.1.1",
      )
    )
    assertFalse(
      RouterGatewayHelper.isAllowedRouterNavigationUrl(
        url = "http://192.168.0.1/",
        expectedGatewayIp = "192.168.1.1",
      )
    )
    assertFalse(
      RouterGatewayHelper.isAllowedRouterNavigationUrl(
        url = "file:///etc/passwd",
        expectedGatewayIp = "192.168.1.1",
      )
    )
    assertFalse(
      RouterGatewayHelper.isAllowedRouterNavigationUrl(
        url = "https://evil.example.com/",
        expectedGatewayIp = "192.168.1.1",
      )
    )

    assertTrue(RouterGatewayHelper.isAllowedSpeedtestUrl("https://www.speedtest.net/"))
    assertTrue(RouterGatewayHelper.isAllowedSpeedtestUrl("https://cdn.ookla.com/app.js"))
    assertFalse(RouterGatewayHelper.isAllowedSpeedtestUrl("http://www.speedtest.net/"))
    assertFalse(RouterGatewayHelper.isAllowedSpeedtestUrl("javascript:alert(1)"))
    assertFalse(RouterGatewayHelper.isAllowedSpeedtestUrl("https://phishing.example.com/"))
  }

  @Test
  fun routerBrandPresets_includeAllFourRequiredBrandsAndFallbackUrls() {
    val names = RouterBrand.entries.map { it.displayName }
    assertTrue(names.contains("Syrotech / Netlink [192.168.1.1]"))
    assertTrue(names.contains("TP-Link [192.168.0.1]"))
    assertTrue(names.contains("Tenda [192.168.0.1]"))
    assertTrue(names.contains("D-Link / Mercusys"))
    assertEquals(
      "192.168.0.1",
      RouterGatewayHelper.resolveSafeGatewayIp(preferredIp = "8.8.8.8", fallbackBrand = RouterBrand.TP_LINK),
    )
    assertEquals("http://192.168.1.1/", RouterGatewayHelper.buildAdminUrl("192.168.1.1"))
  }
}
