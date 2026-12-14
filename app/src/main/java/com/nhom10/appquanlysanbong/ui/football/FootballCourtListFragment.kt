package com.nhom10.appquanlysanbong.ui.football

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.Court
import com.nhom10.appquanlysanbong.data.Sport
import com.nhom10.appquanlysanbong.data.courts.displayName
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CourtTypeItem
import com.nhom10.appquanlysanbong.data.remote.CourtTypeRepository
import com.nhom10.appquanlysanbong.ui.common.catalogFilters
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.databinding.FragmentFootballCourtListBinding
import com.nhom10.appquanlysanbong.databinding.ItemFootballCourtBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.setSportArtwork
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import kotlinx.coroutines.launch

/** KH-32 Danh sách sân bóng đá. */
class FootballCourtListFragment : Fragment(R.layout.fragment_football_court_list) {

    private var _binding: FragmentFootballCourtListBinding? = null
    private val binding get() = _binding!!

    private var selectedType: String? = null
    private var types = emptyList<CourtTypeItem>()
    private var courts: List<Court>? = null
    private var error: String? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentFootballCourtListBinding.bind(view)
        if (savedInstanceState != null) selectedType = savedInstanceState.getString("type")

        val navigator = requireActivity() as Navigator
        binding.appbar.tvAppbarTitle.text = "Danh sách sân"
        binding.appbar.btnBack.setOnClickListener {
            requireActivity().onBackPressedDispatcher.onBackPressed()
        }

        BottomNav.setup(binding.bottomNav, NavTab.HOME, navigator)

        renderCourts(navigator)
        viewLifecycleOwner.lifecycleScope.launch {
            when (val result = CourtTypeRepository.catalog(Sport.FOOTBALL.code)) {
                is AuthResult.Success -> types = result.data.orEmpty()
                is AuthResult.Failure -> error = result.message
            }
            when (val result = CustomerSocialRepository.getCourts()) {
                is AuthResult.Success -> courts = result.data.orEmpty().filter { it.maMon == Sport.FOOTBALL.code }
                is AuthResult.Failure -> error = result.message
            }
            courts?.firstOrNull()?.let { binding.appbar.tvAppbarTitle.text = "Sân ${it.tenMon}" }
            renderCourts(navigator)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("type", selectedType)
    }

    private fun renderCourts(navigator: Navigator) {
        binding.typeFilters.catalogFilters(types.map { it.maLoaiSan to it.tenLoaiSan }, selectedType, "Mọi loại sân") {
            selectedType = it
            renderCourts(navigator)
        }
        binding.llFootballCourts.removeAllViews()
        val filtered = courts.orEmpty().filter { selectedType == null || it.maLoaiSan == selectedType }

        if (filtered.isEmpty()) binding.llFootballCourts.addView(TextView(requireContext()).apply {
            text = error ?: if (courts == null) "Đang tải danh sách sân…" else "Chưa có sân phù hợp."
        })
        filtered.forEach { court ->
            val cardBinding = ItemFootballCourtBinding.inflate(layoutInflater, binding.llFootballCourts, false)
            cardBinding.ivCourtArt.setSportArtwork(court.maMon)
            cardBinding.tvCourtName.text = court.displayName
            cardBinding.tvCourtStatus.text = if (court.available) "Hoạt động" else "Tạm ngưng"
            cardBinding.tvCourtStatus.statusBadge(if (court.available) Tone.SUCCESS else Tone.NEUTRAL)
            cardBinding.tvCourtSub.text = "${court.playersPerSide ?: "—"} người mỗi bên · ${court.tenLoaiSan ?: court.tenMon}"
            cardBinding.tvCourtPrice.text = court.priceFrom

            cardBinding.root.setOnClickListener {
                navigator.navigateTo(FootballCourtDetailFragment.newInstance(court.id))
            }

            binding.llFootballCourts.addView(cardBinding.root)
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
