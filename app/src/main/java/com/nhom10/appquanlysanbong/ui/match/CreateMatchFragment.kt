package com.nhom10.appquanlysanbong.ui.match

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.nhom10.appquanlysanbong.data.courts.displayName
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingRepository
import com.nhom10.appquanlysanbong.data.remote.CustomerBookingItemDto
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.remote.toReservation
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentCreateMatchBinding
import com.nhom10.appquanlysanbong.databinding.ItemChipBinding
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.launch

/** KH-12 Tạo trận: chọn loại trận, số người cần thêm, trình độ và tính tiền mỗi người. */
class CreateMatchFragment : Fragment(R.layout.fragment_create_match) {

    private var _binding: FragmentCreateMatchBinding? = null
    private val binding get() = _binding!!

    private var isFindFriends = true
    private var extraPlayers = 2
    private var selectedLevelIndex = 1 // Trung bình
    private val levelOptions = listOf("Vui vẻ", "Trung bình", "Khá", "Mạnh")
    private val levelChips = mutableListOf<TextView>()

    private var courtPriceVnd: Int? = null
    private var choosingCourt = false
    private val hostCount = 2
    private var activeBookingId: String? = null
    private var activeCourtId: String? = null
    private var profileLevelIndex = 1

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentCreateMatchBinding.bind(view)
        binding.tvMatchCourt.text = "Chọn sân hoặc dùng phiếu đặt"
        binding.tvMatchSlotInfo.text = "Đang tải phiếu đặt…"
        binding.tvMatchCourt.isEnabled = false
        binding.tvMatchCourt.setOnClickListener { chooseCourt() }
        binding.btnCreateMatch.isEnabled = false
        choosingCourt = false

        binding.appbar.tvAppbarTitle.text = "Tạo trận"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.btnTypeOpponent.setOnClickListener {
            isFindFriends = false
            renderTypeToggle()
        }
        binding.btnTypeFriends.setOnClickListener {
            isFindFriends = true
            renderTypeToggle()
        }

        binding.btnMinus.setOnClickListener {
            if (extraPlayers > 1) {
                extraPlayers--
                renderPlayersAndCost()
            }
        }
        binding.btnPlus.setOnClickListener {
            if (extraPlayers < 18) {
                extraPlayers++
                renderPlayersAndCost()
            }
        }

        binding.tvProfileLevel.text = "Theo hồ sơ: ${levelOptions[profileLevelIndex]}"
        binding.btnSuggestLevel.setOnClickListener {
            selectedLevelIndex = profileLevelIndex
            renderLevelChips()
        }

        buildLevelChips()
        renderTypeToggle()
        renderLevelChips()
        renderPlayersAndCost()
        loadFromDatabase()

        binding.btnCreateMatch.setOnClickListener {
            val modeCode = if (isFindFriends) "TIM_BAN_CHOI" else "BAT_DOI"
            val levelLabel = levelOptions[selectedLevelIndex]
            val nearby = binding.swNearby.isChecked
            if (SessionStore.current.role != Role.CUSTOMER) {
                Toast.makeText(requireContext(), "Vui lòng đăng nhập tài khoản khách hàng.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (choosingCourt || activeCourtId == null) return@setOnClickListener
            binding.btnCreateMatch.isEnabled = false
            binding.tvMatchCourt.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val res = CustomerSocialRepository.createMatch(
                    maDatSan = activeBookingId,
                    maSan = activeCourtId,
                    loaiTran = modeCode,
                    soNguoiCanThem = extraPlayers,
                    trinhDo = levelLabel,
                    hienThiGanDay = nearby
                )
                if (_binding == null || !isAdded) return@launch
                binding.btnCreateMatch.isEnabled = true
                binding.tvMatchCourt.isEnabled = true
                when (res) {
                    is AuthResult.Success -> {
                        if (res.data == null) {
                            Toast.makeText(requireContext(), "Máy chủ chưa trả thông tin trận.", Toast.LENGTH_LONG).show()
                            return@launch
                        }
                        Toast.makeText(requireContext(), "Đã tạo trận thành công!", Toast.LENGTH_SHORT).show()
                        (requireActivity() as Navigator).navigateAsRoot(FindMatchFragment())
                    }
                    is AuthResult.Failure -> {
                        Toast.makeText(requireContext(), res.message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun loadFromDatabase() {
        if (SessionStore.current.role != Role.CUSTOMER) return
        viewLifecycleOwner.lifecycleScope.launch {
            launch {
                val profileRes = CustomerSocialRepository.getProfile()
                if (_binding != null && isAdded && profileRes is AuthResult.Success && profileRes.data != null) {
                    val level = profileRes.data.trinhDo
                    val idx = levelOptions.indexOf(level)
                    if (idx >= 0) {
                        profileLevelIndex = idx
                        selectedLevelIndex = idx
                        binding.tvProfileLevel.text = "Theo hồ sơ: $level"
                        renderLevelChips()
                    }
                }
            }
            launch {
                val bookingsRes = CustomerBookingRepository.myBookings()
                if (_binding == null || !isAdded) return@launch
                binding.tvMatchCourt.isEnabled = true
                val active = (bookingsRes as? AuthResult.Success<List<CustomerBookingItemDto>>)?.data.orEmpty()
                    .firstOrNull { it.trangThai in setOf("DA_XAC_NHAN", "DA_COC", "CHO_COC", "GIU_CHO") }
                if (active != null) {
                    val booking = active.toReservation()
                    activeBookingId = booking.id
                    activeCourtId = active.maSan
                    courtPriceVnd = booking.total
                    binding.tvMatchCourt.text = booking.courtName
                    binding.tvMatchSlotInfo.text = "${booking.dateLabel} · ${booking.timeLabel} · Phiếu ${booking.id}"
                    binding.btnCreateMatch.isEnabled = true
                } else {
                    binding.tvMatchCourt.text = "Chọn sân"
                    binding.tvMatchSlotInfo.text = "Chưa chọn sân cho trận."
                }
                renderPlayersAndCost()
            }
        }
    }

    private fun chooseCourt() {
        if (choosingCourt || SessionStore.current.role != Role.CUSTOMER) return
        choosingCourt = true
        viewLifecycleOwner.lifecycleScope.launch {
            val result = CustomerSocialRepository.getCourts()
            choosingCourt = false
            when (result) {
                is AuthResult.Failure -> Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show()
                is AuthResult.Success -> {
                    val choices = result.data.orEmpty().filter { it.available }
                    if (choices.isEmpty()) {
                        Toast.makeText(requireContext(), "Chưa có sân nhận đặt.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    AlertDialog.Builder(requireContext()).setTitle("Chọn sân và môn thể thao")
                        .setItems(choices.map { it.displayName }.toTypedArray()) { _, index ->
                            val screen = _binding ?: return@setItems
                            val court = choices[index]
                            activeBookingId = null
                            activeCourtId = court.id
                            courtPriceVnd = null
                            screen.tvMatchCourt.text = court.displayName
                            screen.tvMatchSlotInfo.text = "Ngày mai · 17:00 – 19:00"
                            screen.btnCreateMatch.isEnabled = true
                            renderPlayersAndCost()
                        }.setNegativeButton("Quay lại", null).show()
                }
            }
        }
    }

    private fun buildLevelChips() {
        binding.llLevels.removeAllViews()
        levelChips.clear()
        levelOptions.forEachIndexed { index, label ->
            val chip = ItemChipBinding.inflate(layoutInflater, binding.llLevels, false).root
            chip.text = label
            (chip.layoutParams as LinearLayout.LayoutParams).marginStart = if (index == 0) 0 else dp(8)
            chip.setOnClickListener {
                selectedLevelIndex = index
                renderLevelChips()
            }
            binding.llLevels.addView(chip)
            levelChips.add(chip)
        }
    }

    private fun renderTypeToggle() {
        val ctx = requireContext()
        val activeColor = ContextCompat.getColor(ctx, R.color.text_primary)
        val mutedColor = ContextCompat.getColor(ctx, R.color.text_muted)

        if (!isFindFriends) {
            binding.btnTypeOpponent.setBackgroundResource(R.drawable.bg_card)
            binding.btnTypeFriends.setBackgroundColor(Color.TRANSPARENT)
        } else {
            binding.btnTypeFriends.setBackgroundResource(R.drawable.bg_card)
            binding.btnTypeOpponent.setBackgroundColor(Color.TRANSPARENT)
        }

        binding.btnTypeOpponent.setTextColor(if (!isFindFriends) activeColor else mutedColor)
        binding.btnTypeOpponent.setTypeface(null, if (!isFindFriends) Typeface.BOLD else Typeface.NORMAL)

        binding.btnTypeFriends.setTextColor(if (isFindFriends) activeColor else mutedColor)
        binding.btnTypeFriends.setTypeface(null, if (isFindFriends) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun renderLevelChips() {
        val brand = ContextCompat.getColor(requireContext(), R.color.brand)
        val primary = ContextCompat.getColor(requireContext(), R.color.text_primary)
        levelChips.forEachIndexed { idx, chip ->
            val selected = idx == selectedLevelIndex
            chip.backgroundTintList = if (selected) ColorStateList.valueOf(brand) else null
            chip.setTextColor(if (selected) Color.WHITE else primary)
            chip.setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    private fun renderPlayersAndCost() {
        val totalPlayers = hostCount + extraPlayers
        val perPerson = courtPriceVnd?.div(totalPlayers)

        binding.tvExtraPlayers.text = extraPlayers.toString()
        binding.tvCourtPrice.text = courtPriceVnd?.vnd() ?: "Theo bảng giá khi tạo trận"
        binding.tvTotalPlayers.text = totalPlayers.toString()
        binding.tvPerPerson.text = perPerson?.vnd() ?: "—"
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}