package com.nhom10.appquanlysanbong.ui.pass

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.PassItem
import com.nhom10.appquanlysanbong.databinding.FragmentPassExpiredBinding
import com.nhom10.appquanlysanbong.ui.courts.CourtListFragment

/** KH-27 Tin pass đã hết hạn. */
class PassExpiredFragment : Fragment(R.layout.fragment_pass_expired) {

    private var _binding: FragmentPassExpiredBinding? = null
    private val binding get() = _binding!!

    private lateinit var passItem: PassItem

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        passItem = requireArguments().getSerializable(ARG_ITEM) as PassItem
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentPassExpiredBinding.bind(view)

        val navigator = requireActivity() as Navigator

        binding.tvCourt.text = passItem.courtName
        binding.tvDatetime.text = "${passItem.date} · ${passItem.time}"
        binding.tvPassCode.text = passItem.passCode

        binding.btnOtherPass.setOnClickListener {
            navigator.navigateAsRoot(PassMarketFragment())
        }
        binding.btnHome.setOnClickListener {
            navigator.navigateAsRoot(CourtListFragment())
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        private const val ARG_ITEM = "pass_item"
        fun newInstance(item: PassItem) = PassExpiredFragment().apply {
            arguments = Bundle().apply { putSerializable(ARG_ITEM, item) }
        }
    }
}
