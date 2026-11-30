package com.gopal.assistant

import android.app.Application
import com.gopal.assistant.voice.AssistantRuntime

class GopalApplication : Application() {

  lateinit var runtime: AssistantRuntime
    private set

  override fun onCreate() {
    super.onCreate()
    runtime = AssistantRuntime(this)
  }
}
