package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import com.nhom10.appquanlysanbong.data.toPassItem
import android.view.Gravity
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.Sport
import com.nhom10.appquanlysanbong.data.booking.Reservation
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.remote.toReservation
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentPassListBinding
import com.nhom10.appquanlysanbong.databinding.ItemPassCardBinding
import com.nhom10.appquanlysanbong.ui.booking.BookingDetailFragment
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.catalogFilters
import com.nhom10.appquanlysanbong.ui.common.setSportArtwork
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.launch

/** KH-21 Chợ pass sân: danh sách các suất đăng pass chuẩn API & SQL Server. */
open class PassMarketFragment : Fragment(R.layout.fragment_pass_list) {

    private var _binding: FragmentPassListBinding? = null
    private val binding get() = _binding!!
    private var remoteMarket: List<Reservation>? = null
    private var selectedSport: String? = null

    private var marketError: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPassListBinding.bind(view)
        if (savedInstanceState != null) selectedSport = savedInstanceState.getString("pass_sport")

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Sân đang được pass"
        binding.appbar.btnBack.visibility = View.VISIBLE
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.HOME, navigator)

        binding.btnPostPass.setOnClickListener {
            navigator.navigateTo(SelectBookingPassFragment())
        }

        remoteMarket = null
        marketError = if (SessionStore.current.role == Role.CUSTOMER) null else "Đăng nhập để xem tin pass."
        renderPassList(navigator)

        if (SessionStore.current.role == Role.CUSTOMER) {
            viewLifecycleOwner.lifecycleScope.launch {
                when (val result = CustomerBookingRepository.getPassMarket()) {
                    is AuthResult.Success -> {
                        val mapped = result.data.orEmpty().map { it.toReservation() }
                        remoteMarket = mapped
                    }
                    is AuthResult.Failure -> marketError = result.message
                }
                if (_binding != null) renderPassList(navigator)
            }
        }
    }

    private fun renderPassList(navigator: Navigator) {
        binding.llPassList.removeAllViews()
        val ctx = requireContext()

        val loaded = remoteMarket.orEmpty()
        val sports = loaded.mapNotNull { booking ->
            val code = booking.maMon?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            code to (booking.tenMon?.takeIf { it.isNotBlank() } ?: Sport.fromCode(code)?.label ?: code)
        }.distinctBy { it.first }
        if (remoteMarket != null && sports.none { it.first == selectedSport }) selectedSport = null
        val showFilters = sports.size > 1 ||
            (sports.isNotEmpty() && loaded.any { it.maMon.isNullOrBlank() })
        binding.passFiltersScroll.visibility = if (showFilters) View.VISIBLE else View.GONE
        if (showFilters) binding.passSportFilters.catalogFilters(sports, selectedSport, "Mọi môn") { code ->
            if (selectedSport != code) {
                selectedSport = code
                renderPassList(navigator)
            }
        }
        val marketBookings = loaded.filter { selectedSport == null || it.maMon == selectedSport }

        val myId = SessionStore.current.id
        val myPhone = SessionStore.current.phone
        val myProfileId = SessionStore.current.profileId ?: myId

        if (marketBookings.isEmpty()) {
            binding.llPassList.addView(TextView(ctx).apply {
                text = marketError ?: if (remoteMarket == null) "Đang tải tin pass…" else "Hiện chưa có sân nào đang được pass."
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(ContextCompat.getColor(ctx, R.color.text_muted))
                val padding = resources.getDimensionPixelSize(R.dimen.screen_padding)
                setPadding(0, padding, 0, padding)
            })
        } else {
            val now = System.currentTimeMillis()
            marketBookings.forEach { b ->
                val isMine = b.ownerId == myId || b.ownerId == myProfileId || b.ownerId == myPhone
                val card = ItemPassCardBinding.inflate(layoutInflater, binding.llPassList, false)
                card.ivCourtArt.setSportArtwork(b.maMon)
                card.tvCourtName.text = b.courtName

                if (isMine) {
                    card.tvTimerBadge.text = "Tin của tôi"
                    card.tvTimerBadge.statusBadge(Tone.INFO)

                    card.btnViewDetail.text = "Xem tin của tôi"
                    card.btnViewDetail.setBackgroundResource(R.drawable.bg_outline)
                    card.btnViewDetail.setTextColor(ContextCompat.getColor(ctx, R.color.brand))
                    card.btnViewDetail.setOnClickListener {
                        navigator.navigateTo(BookingDetailFragment.forBooking(b.id))
                    }
                } else {
                    val remainMs = ScheduleDays.startMillis(b.day, b.start, b.startTime.takeLast(2).toInt()) - System.currentTimeMillis()
                    val remainHours = (remainMs / (3600 * 1000L)).coerceAtLeast(0)
                    val badgeText = when {
                        remainMs <= 0 -> "Sắp hết hạn"
                        remainHours < 2 -> "Sắp hết hạn"
                        remainHours >= 48 -> "Còn ${remainHours / 24} ngày"
                        else -> "Còn $remainHours giờ"
                    }
                    val isWarning = remainHours < 2
                    card.tvTimerBadge.text = badgeText
                    card.tvTimerBadge.statusBadge(if (isWarning) Tone.WARNING else Tone.INFO)

                    card.btnViewDetail.text = "Xem chi tiết"
                    card.btnViewDetail.setBackgroundResource(R.drawable.bg_button_primary)
                    card.btnViewDetail.setTextColor(ContextCompat.getColor(ctx, android.R.color.white))
                    card.btnViewDetail.setOnClickListener {
                        navigator.navigateTo(PassDetailFragment.newInstance(b.toPassItem()))
                    }
                }

                card.tvDatetime.text = "${b.dateLabel} · ${b.timeLabel}"
                card.tvTotalPrice.text = b.total.vnd()
                card.tvDepositPrice.text = b.passPrice.vnd()
                card.tvRemainPrice.text = (b.total - b.deposit).vnd()
                binding.llPassList.addView(card.root)
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("pass_sport", selectedSport)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
