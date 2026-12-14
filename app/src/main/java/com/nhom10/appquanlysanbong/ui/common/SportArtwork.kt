package com.nhom10.appquanlysanbong.ui.common

import android.widget.ImageView
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.Sport

internal fun ImageView.setSportArtwork(sportCode: String?) {
    val art = when (sportCode) {
        Sport.FOOTBALL.code -> R.drawable.art_sport_football
        Sport.BADMINTON.code -> R.drawable.art_sport_badminton
        Sport.PICKLEBALL.code -> R.drawable.art_sport_pickleball
        Sport.VOLLEYBALL.code -> R.drawable.art_sport_volleyball
        else -> R.drawable.art_sport_court
    }
    setImageResource(art)
}
