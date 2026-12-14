
package com.nhom10.appquanlysanbong.ui.match

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.nhom10.appquanlysanbong.ui.common.setChipSelected
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.remote.OpenMatchItemDto
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.ui.common.sportFilters
import kotlinx.coroutines.Job
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentFindMatchBinding
import com.nhom10.appquanlysanbong.databinding.ItemMatchCardBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.tintBackground
import com.nhom10.appquanlysanbong.ui.common.vnd
import com.nhom10.appquanlysanbong.ui.matchmaking.MatchmakingRequestFragment
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/** KH-11: Tìm trận và tìm bạn chơi. */
class FindMatchFragment : Fragment(R.layout.fragment_find_match) {

    private var _binding: FragmentFindMatchBinding? = null
    private val binding get() = _binding!!

    private var matches: List<OpenMatchItemDto> = emptyList()
    private var userLevel = "Trung bình"
    private val allLevels = listOf("Vui vẻ", "Trung bình", "Khá", "Mạnh")

    private var selectedSport: String? = null
    private var sports = emptyList<ReceptionSport>()
    private var sportError: String? = null
    private var matchError: String? = null
    private var loading = false
    private var request: Job? = null
    private var todayOnly = false
    private var selectedMode = "Tìm bạn chơi"
    private var suggestionsOnly = false
    private val suggestedLevels: List<String>
        get() = allLevels.drop(allLevels.indexOf(userLevel).coerceAtLeast(0)).take(2)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        _binding = FragmentFindMatchBinding.bind(view)
        if (savedInstanceState != null) selectedSport = savedInstanceState.getString("sport")

        BottomNav.setup(
            binding.bottomNav,
            NavTab.MATCH,
            requireActivity() as Navigator
        )

        binding.tvCreateMatch.setOnClickListener {
            (requireActivity() as Navigator).navigateTo(CreateMatchFragment())
        }

        binding.btnStaffMatch.setOnClickListener {
            (requireActivity() as Navigator).navigateTo(MatchmakingRequestFragment())
        }

        binding.tabFindOpponent.setOnClickListener {
            selectedMode = "Bắt đối"
            updateModeStyles()
            loadMatchesFromDatabase()
        }

        binding.tabFindFriends.setOnClickListener {
            selectedMode = "Tìm bạn chơi"
            updateModeStyles()
            loadMatchesFromDatabase()
        }

        binding.chipNear.setOnClickListener {
            todayOnly = false
            updateFilterStyles()
            loadMatchesFromDatabase()
        }

        binding.chipToday.setOnClickListener {
            todayOnly = true
            updateFilterStyles()
            loadMatchesFromDatabase()
        }

        binding.btnMatchSuggestions.setOnClickListener {
            suggestionsOnly = !suggestionsOnly
            renderMatches()
        }

        updateModeStyles()
        updateFilterStyles()
        renderMatches()
        if (SessionStore.current.role == Role.CUSTOMER) {
            viewLifecycleOwner.lifecycleScope.launch {
                val result = CustomerSocialRepository.getProfile()
                if (result is AuthResult.Success) result.data?.let {
                    userLevel = it.trinhDo
                    renderMatches()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = SportCatalogRepository.sports()) {
                is AuthResult.Success -> { sports = result.data.orEmpty(); sportError = null }
                is AuthResult.Failure -> sportError = result.message
            }
            updateFilterStyles()
            renderMatches()
        }
        loadMatchesFromDatabase()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("sport", selectedSport)
    }

    private fun loadMatchesFromDatabase() {
        request?.cancel()
        loading = true
        matchError = null
        matches = emptyList()
        renderMatches()
        val mode = if (selectedMode == "Bắt đối") "BAT_DOI" else "TIM_BAN_CHOI"
        request = viewLifecycleOwner.lifecycleScope.launch {
            when (val result = CustomerSocialRepository.getMatches(mode = mode, sport = selectedSport, todayOnly = todayOnly)) {
                is AuthResult.Success -> matches = result.data.orEmpty()
                is AuthResult.Failure -> matchError = result.message
            }
            loading = false
            renderMatches()
        }
    }

    private fun updateModeStyles() {
        val ctx = requireContext()
        val opponentSelected = selectedMode == "Bắt đối"

        if (opponentSelected) {
            binding.tabFindOpponent.setBackgroundResource(R.drawable.bg_card)
        } else {
            binding.tabFindOpponent.setBackgroundColor(Color.TRANSPARENT)
        }

        if (!opponentSelected) {
            binding.tabFindFriends.setBackgroundResource(R.drawable.bg_card)
        } else {
            binding.tabFindFriends.setBackgroundColor(Color.TRANSPARENT)
        }

        binding.tabFindOpponent.setTextColor(
            ContextCompat.getColor(
                ctx,
                if (opponentSelected) R.color.text_primary
                else R.color.text_muted
            )
        )

        binding.tabFindFriends.setTextColor(
            ContextCompat.getColor(
                ctx,
                if (!opponentSelected) R.color.text_primary
                else R.color.text_muted
            )
        )

        binding.tabFindOpponent.setTypeface(
            null,
            if (opponentSelected) Typeface.BOLD else Typeface.NORMAL
        )

        binding.tabFindFriends.setTypeface(
            null,
            if (!opponentSelected) Typeface.BOLD else Typeface.NORMAL
        )
    }

    private fun updateFilterStyles() {
        binding.chipNear.setChipSelected(!todayOnly)
        binding.chipToday.setChipSelected(todayOnly)
        binding.sportFilters.sportFilters(sports, selectedSport) {
            if (it != selectedSport) {
                selectedSport = it
                updateFilterStyles()
                loadMatchesFromDatabase()
            }
        }
    }

    private fun renderMatches() {
        binding.btnMatchSuggestions.setText(if (suggestionsOnly) R.string.match_suggestions_reset else R.string.match_suggestions_show)
        binding.btnMatchSuggestions.isSelected = suggestionsOnly
        val filtered = matches.filter { match ->
            (selectedSport == null || match.maMon == selectedSport) &&
                (!suggestionsOnly || match.trinhDo in suggestedLevels)
        }

        binding.llMatches.removeAllViews()

        if (filtered.isEmpty() || sportError != null) {
            binding.llMatches.addView(TextView(requireContext()).apply {
                text = matchError ?: sportError ?: if (loading) "Đang tải danh sách trận…" else "Chưa có trận phù hợp với bộ lọc."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(
                    ContextCompat.getColor(
                        requireContext(),
                        R.color.text_muted
                    )
                )
                setPadding(0, dp(24), 0, dp(24))
            })
        }

        filtered.forEach { match ->
            binding.llMatches.addView(createMatchCard(match))
        }
    }

    private fun createMatchCard(match: OpenMatchItemDto): View {
        val ctx = requireContext()
        val card = ItemMatchCardBinding.inflate(layoutInflater, binding.llMatches, false)
        card.matchCourt.text = "${match.tenSan} · ${match.tenMon}"
        card.matchLevel.text = match.trinhDo
        card.matchSchedule.text = formatSchedule(match.batDau, match.ketThuc, match.khoangCachKm)
        card.matchPlayers.text = "${match.soNguoiHienTai}/${match.soNguoiToiDa} người"
        val missing = (match.soNguoiToiDa - match.soNguoiHienTai).coerceAtLeast(0)
        card.matchMissing.text = if (missing > 0) "Còn thiếu $missing" else "Đã đủ người"
        card.matchPrice.text = "${match.tienMoiNguoi.roundToInt().vnd()}/người"

        val isPreferredLevel = match.trinhDo == userLevel
        card.matchLevel.tintBackground(if (isPreferredLevel) R.color.warning_bg else R.color.brand_tint)
        card.matchLevel.setTextColor(ContextCompat.getColor(ctx,
            if (isPreferredLevel) R.color.warning_text else R.color.brand))
        if (isPreferredLevel) {
            val brand = ContextCompat.getColor(ctx, R.color.brand)
            val stroke = ColorUtils.blendARGB(brand, Color.WHITE, 0.35f)
            (card.root.background.mutate() as? GradientDrawable)?.setStroke(dp(2), stroke)
        }

        card.matchProgress.max = match.soNguoiToiDa.coerceAtLeast(1)
        card.matchProgress.progress = match.soNguoiHienTai.coerceIn(0, card.matchProgress.max)

        when {
            match.laChuTran -> {
                card.matchAction.text = "Trận của bạn"
                card.matchAction.isEnabled = false
            }
            match.daThamGia -> {
                card.matchAction.text = "Đã tham gia"
                card.matchAction.isEnabled = false
            }
            missing == 0 -> {
                card.matchAction.text = "Đã đủ"
                card.matchAction.isEnabled = false
            }
            else -> {
                card.matchAction.isEnabled = true
                card.matchAction.text = if (selectedMode == "Bắt đối") "Gửi lời mời" else "Tham gia"
                card.matchAction.setOnClickListener {
                    if (SessionStore.current.role != Role.CUSTOMER) {
                        Toast.makeText(ctx, "Vui lòng đăng nhập tài khoản khách hàng.", Toast.LENGTH_SHORT).show()
                        return@setOnClickListener
                    }
                    card.matchAction.isEnabled = false
                    viewLifecycleOwner.lifecycleScope.launch {
                        val res = CustomerSocialRepository.joinMatch(match.maTran)
                        if (_binding == null || !isAdded) return@launch
                        when (res) {
                            is AuthResult.Success -> {
                                Toast.makeText(ctx, "Đã tham gia trận thành công!", Toast.LENGTH_SHORT).show()
                                loadMatchesFromDatabase()
                            }
                            is AuthResult.Failure -> {
                                card.matchAction.isEnabled = true
                                Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
        return card.root
    }

    private fun formatSchedule(startIso: String, endIso: String, distanceKm: Double): String {
        val inFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT)
        val dayFmt = SimpleDateFormat("dd/MM", Locale.ROOT)
        val timeFmt = SimpleDateFormat("HH:mm", Locale.ROOT)
        val start = runCatching { inFmt.parse(startIso.take(19)) }.getOrNull()
        val end = runCatching { inFmt.parse(endIso.take(19)) }.getOrNull()
        val datePart = if (start != null) dayFmt.format(start) else startIso.take(10)
        val timePart = if (start != null && end != null) "${timeFmt.format(start)} – ${timeFmt.format(end)}" else ""
        return "$datePart · $timePart · cách ${String.format(Locale.forLanguageTag("vi-VN"), "%.1f", distanceKm)} km"
    }

    private fun comingSoon() {
        Toast.makeText(
            requireContext(),
            R.string.msg_coming_soon,
            Toast.LENGTH_SHORT
        ).show()
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
