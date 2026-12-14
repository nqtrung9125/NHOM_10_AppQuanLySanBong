package com.nhom10.appquanlysanbong.ui.football

import android.os.Bundle
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.data.Court
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import kotlinx.coroutines.launch
import com.nhom10.appquanlysanbong.data.courts.displayName
import com.nhom10.appquanlysanbong.databinding.FragmentFootballCourtDetailBinding
import com.nhom10.appquanlysanbong.databinding.ItemRowBinding
import com.nhom10.appquanlysanbong.ui.booking.BookingFragment
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.setSportArtwork

/** KH-43. Bảng giá hiện tại và lối vào luồng đặt sân dùng chung. */
class FootballCourtDetailFragment : Fragment(R.layout.fragment_football_court_detail) {

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val screen = FragmentFootballCourtDetailBinding.bind(view)
        val navigator = requireActivity() as Navigator
        screen.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }
        BottomNav.setup(screen.bottomNav, NavTab.HOME, navigator)
        screen.btnPickTime.isVisible = false
        screen.tvSubtitle.text = "Đang tải thông tin sân…"
        val id = arguments?.getString(COURT_ID)
        if (id == null) {
            screen.tvSubtitle.text = "Không tìm thấy sân."
            return
        }
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = CustomerSocialRepository.getCourt(id)) {
                is AuthResult.Success -> {
                    val court = result.data
                    if (court == null) screen.tvSubtitle.text = "Không tìm thấy sân."
                    else renderCourt(screen, court, navigator)
                }
                is AuthResult.Failure -> screen.tvSubtitle.text = result.message
            }
        }
    }

    private fun renderCourt(screen: FragmentFootballCourtDetailBinding, court: Court, navigator: Navigator) {
        screen.ivCourtArt.setSportArtwork(court.maMon)
        screen.appbar.tvAppbarTitle.text = court.displayName
        screen.tvSubtitle.text = if (court.available) "${court.playersPerSide ?: "—"} người mỗi bên" else "Sân đang tạm ngưng"
        screen.tvAmenities.text = court.description
        screen.tvPricingTitle.text = "Bảng giá · ${court.tenLoaiSan ?: court.tenMon}"
        court.prices.forEach { price ->
            val row = ItemRowBinding.inflate(layoutInflater, screen.llPriceRows, false)
            row.tvRowLabel.text = price.label
            row.tvRowValue.text = price.price
            screen.llPriceRows.addView(row.root)
        }
        screen.btnPickTime.isVisible = court.available
        screen.btnPickTime.setOnClickListener {
            navigator.navigateTo(BookingFragment.newInstance(court.id))
        }
    }

    companion object {
        private const val COURT_ID = "court_id"

        fun newInstance(courtId: String) = FootballCourtDetailFragment().apply {
            arguments = Bundle().apply { putString(COURT_ID, courtId) }
        }
    }
}
