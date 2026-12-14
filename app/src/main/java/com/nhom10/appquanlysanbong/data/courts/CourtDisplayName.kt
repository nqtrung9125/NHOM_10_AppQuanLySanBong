package com.nhom10.appquanlysanbong.data.courts

import com.nhom10.appquanlysanbong.data.Court

val Court.displayName: String
    get() = "$name · $tenMon"
