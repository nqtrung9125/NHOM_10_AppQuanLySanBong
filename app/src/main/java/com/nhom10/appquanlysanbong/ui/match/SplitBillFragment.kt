package com.nhom10.appquanlysanbong.ui.match

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.remote.SplitBillDto
import com.nhom10.appquanlysanbong.data.remote.SplitBillMemberDto
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import com.nhom10.appquanlysanbong.databinding.FragmentSplitBillBinding
import com.nhom10.appquanlysanbong.ui.common.vnd
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** KH-13 Chia tiền nhóm: dữ liệu từ SQL Server, nhắc người chưa trả và chia sẻ link. */
class SplitBillFragment : Fragment(R.layout.fragment_split_bill) {

    private var _binding: FragmentSplitBillBinding? = null
    private val binding get() = _binding!!

    private var currentBill: SplitBillDto? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentSplitBillBinding.bind(view)

        binding.appbar.tvAppbarTitle.text = "Chia tiền nhóm"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.btnShareLink.setOnClickListener {
            val bill = currentBill
            val shareText = if (bill != null) {
                "Chia tiền ${bill.tieuDe} — Mỗi người ${bill.tienMoiNguoi.roundToInt().vnd()}: ${bill.linkThanhToan ?: "https://vaosan.app/pay/${bill.maChiaTien}"}"
            } else {
                "Chia tiền sân nhóm trên Vào Sân"
            }
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, shareText)
            }
            startActivity(Intent.createChooser(shareIntent, "Chia sẻ link thanh toán"))
        }

        loadSplitBill()
    }

    private fun loadSplitBill() {
        if (SessionStore.current.role != Role.CUSTOMER) return
        viewLifecycleOwner.lifecycleScope.launch {
            val res = CustomerSocialRepository.getSplitBills()
            if (_binding == null || !isAdded) return@launch
            if (res is AuthResult.Success) {
                val bill = res.data.orEmpty().firstOrNull() ?: return@launch
                renderBill(bill)
            } else if (res is AuthResult.Failure) {
                Toast.makeText(requireContext(), res.message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun renderBill(bill: SplitBillDto) {
        currentBill = bill
        val totalVnd = bill.tongTien.roundToInt().coerceAtLeast(1)
        val collectedVnd = bill.daThu.roundToInt()
        val perShareVnd = bill.tienMoiNguoi.roundToInt()
        val progress = ((collectedVnd * 100L) / totalVnd).toInt().coerceIn(0, 100)

        val unpaid = bill.thanhViens.filter { !it.daThanhToan }
        val paid = bill.thanhViens.filter { it.daThanhToan }

        binding.tvSplitCourt.text = bill.tieuDe
        binding.tvCollectedAmount.text = collectedVnd.vnd()
        binding.tvTargetAmount.text = "/ ${totalVnd.vnd()} đã thu"
        binding.pbSplitProgress.progress = progress
        binding.tvSplitSummary.text =
            "${bill.soNguoiDaTra}/${bill.tongSoNguoi} người đã trả · ${perShareVnd.vnd()} mỗi người"
        binding.tvUnpaidHeader.text = "Chưa trả (${unpaid.size})"
        binding.tvPaidHeader.text = "Đã trả (${paid.size})"

        renderUnpaidList(bill, unpaid)
        renderPaidAvatars(paid)
    }

    private fun renderUnpaidList(bill: SplitBillDto, unpaidMembers: List<SplitBillMemberDto>) {
        binding.llUnpaidList.removeAllViews()
        val ctx = requireContext()
        val brand = ContextCompat.getColor(ctx, R.color.brand)

        unpaidMembers.forEachIndexed { index, member ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(10), 0, dp(10))
            }

            val avatarColor = runCatching { Color.parseColor(member.mauAvatar) }.getOrDefault(brand)
            val avatar = TextView(ctx).apply {
                text = member.chuCaiDau
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_circle)
                backgroundTintList = ColorStateList.valueOf(avatarColor)
                layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
            }
            row.addView(avatar)

            val infoBox = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, dp(8), 0)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            infoBox.addView(TextView(ctx).apply {
                text = member.tenHienThi
                textSize = 14f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
            })
            infoBox.addView(TextView(ctx).apply {
                text = if (member.lanNhacCuoi != null) "Đã gửi nhắc gần đây" else "Chưa thanh toán"
                textSize = 12f
                setTextColor(ContextCompat.getColor(ctx, R.color.warning_text))
            })
            row.addView(infoBox)

            val remindBtn = TextView(ctx).apply {
                text = "Nhắc"
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(brand)
                setPadding(dp(18), dp(8), dp(18), dp(8))
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_outline)
                setOnClickListener {
                    isEnabled = false
                    viewLifecycleOwner.lifecycleScope.launch {
                        val res = CustomerSocialRepository.remindMember(bill.maChiaTien, member.maChiTiet)
                        if (_binding == null || !isAdded) return@launch
                        isEnabled = true
                        if (res is AuthResult.Success && res.data != null) {
                            Toast.makeText(ctx, "Đã gửi lời nhắc tới ${member.tenHienThi}", Toast.LENGTH_SHORT).show()
                            renderBill(res.data)
                        } else if (res is AuthResult.Failure) {
                            Toast.makeText(ctx, res.message, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            row.addView(remindBtn)

            binding.llUnpaidList.addView(row)

            if (index < unpaidMembers.lastIndex) {
                binding.llUnpaidList.addView(View(ctx).apply {
                    setBackgroundColor(ContextCompat.getColor(ctx, R.color.border_card))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                })
            }
        }
    }

    private fun renderPaidAvatars(paidMembers: List<SplitBillMemberDto>) {
        binding.llPaidAvatars.removeAllViews()
        val ctx = requireContext()
        val shown = paidMembers.take(5)
        shown.forEachIndexed { index, member ->
            val avatarColor = runCatching { Color.parseColor(member.mauAvatar) }.getOrDefault(Color.DKGRAY)
            val bubble = TextView(ctx).apply {
                text = member.chuCaiDau
                textSize = 12f
                gravity = Gravity.CENTER
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_icon_circle)
                backgroundTintList = ColorStateList.valueOf(avatarColor)
                layoutParams = LinearLayout.LayoutParams(dp(30), dp(30)).apply {
                    if (index > 0) marginStart = -dp(6)
                }
            }
            binding.llPaidAvatars.addView(bubble)
        }
        val names = shown.joinToString(", ") { it.tenHienThi }
        val extra = paidMembers.size - shown.size
        binding.tvPaidNames.text = if (extra > 0) "$names, +$extra" else names
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
