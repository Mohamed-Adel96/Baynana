package com.example

import android.app.Application
import com.example.core.service.BaynanaAppContainer

class BaynanaApplication : Application() {
    val container: BaynanaAppContainer by lazy { BaynanaAppContainer(this) }
}
