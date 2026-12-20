package com.mynote.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import java.io.File

// Non-exported picker for opt-in provider tests in a disposable preview installation.
class FolderGrantActivity : Activity() {
  override fun onCreate(state: Bundle?) {
    super.onCreate(state)
    check(packageName.endsWith(".preview"))
    if (state == null) startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(67),1)
  }
  override fun onActivityResult(request: Int, result: Int, data: Intent?) {
    val uri = data?.data
    if (result == RESULT_OK && uri != null) {
      contentResolver.takePersistableUriPermission(uri,3)
      File(cacheDir,"folder-test-uri").writeText(uri.toString())
    }
    finish()
  }
}
