package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.booking.ScheduleDays
import com.nhom10.appquanlysanbong.databinding.FragmentPostPassBinding
import com.nhom10.appquanlysanbong.ui.common.vnd

/** KH-29 Đăng pass sân. */
class PostPassFragment : Fragment(R.layout.fragment_post_pass) {

    private var _binding: FragmentPostPassBinding? = null
    private val binding get() = _binding!!

    private var court: String = "Chưa có thông tin sân"
    private var date: String = ""
    private var time: String = ""
    private var total: Int = 0
    private var deposit: Int = 0
    private var bookingCode: String = ""
    private var day: String = ""
    private var startHour: Int = 18

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            court = it.getString(ARG_COURT, court)
            date = it.getString(ARG_DATE, date)
            time = it.getString(ARG_TIME, time)
            total = it.getInt(ARG_TOTAL, total)
            deposit = it.getInt(ARG_DEPOSIT, deposit)
            bookingCode = it.getString(ARG_CODE, bookingCode)
            day = it.getString(ARG_DAY, day)
            if (it.containsKey(ARG_START)) startHour = it.getInt(ARG_START, startHour)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPostPassBinding.bind(view)

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Đăng pass sân"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        binding.tvCourt.text = court
        binding.tvDatetime.text = "$date · $time"
        binding.tvBookingCode.text = bookingCode
        binding.tvTotal.text = total.vnd()
        binding.tvDeposit.text = deposit.vnd()
        binding.tvReceiveBack.text = deposit.vnd()

        val deadlineStr = if (day.isNotBlank()) {
            val startMinute = time.substringBefore(" – ").substringAfter(':').toIntOrNull() ?: 0
            ScheduleDays.deadline(ScheduleDays.startMillis(day, startHour, startMinute))
        } else {
            "—"
        }

        binding.etDeadline.setText(deadlineStr)
        binding.etPassPrice.setText(deposit.toString())

        binding.btnContinue.setOnClickListener {
            val price = binding.etPassPrice.text.toString().trim().toIntOrNull()
            if (price == null || price !in 1..deposit) {
                Toast.makeText(requireContext(), "Giá pass phải lớn hơn 0 và tối đa ${deposit.vnd()}.", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            navigator.navigateTo(
                ConfirmPostPassFragment.newInstance(
                    court = court,
                    date = date,
                    time = time,
                    total = total,
                    bookingCode = bookingCode,
                    passPrice = price,
                    deadline = deadlineStr
                )
            )
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_COURT = "court"
        private const val ARG_DATE = "date"
        private const val ARG_TIME = "time"
        private const val ARG_TOTAL = "total"
        private const val ARG_DEPOSIT = "deposit"
        private const val ARG_CODE = "code"
        private const val ARG_DAY = "day"
        private const val ARG_START = "start"

        fun newInstance(
            court: String, date: String, time: String,
            total: Int, deposit: Int, bookingCode: String,
            day: String? = null, startHour: Int? = null
        ) = PostPassFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_COURT, court)
                putString(ARG_DATE, date)
                putString(ARG_TIME, time)
                putInt(ARG_TOTAL, total)
                putInt(ARG_DEPOSIT, deposit)
                putString(ARG_CODE, bookingCode)
                if (day != null) putString(ARG_DAY, day)
                if (startHour != null) putInt(ARG_START, startHour)
            }
        }
    }
}
