package com.mynote.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class GoogleDriveClientTest {

  @Test
  fun isValidDriveFileId_acceptsStandardIdsAndRejectsMaliciousStrings() {
    assertTrue(GoogleDriveClient.isValidDriveFileId("1IeeiR6RzAK71-oJpC0UrDgyG7x3aFfNh"))
    assertTrue(GoogleDriveClient.isValidDriveFileId("abcDEF12_34-56"))

    assertFalse(GoogleDriveClient.isValidDriveFileId(""))
    assertFalse(GoogleDriveClient.isValidDriveFileId("short"))
    assertFalse(GoogleDriveClient.isValidDriveFileId("1IeeiR6RzAK?alt=json"))
    assertFalse(GoogleDriveClient.isValidDriveFileId("../../secrets"))
    assertFalse(GoogleDriveClient.isValidDriveFileId("1Ieei R6RzAK"))
  }

  @Test
  fun driveUnauthorizedException_isRecognizableAsIOException() {
    val ex: Throwable = DriveUnauthorizedException("HTTP 401")
    assertTrue(ex is DriveUnauthorizedException)
    assertTrue(ex is IOException)
  }
}
