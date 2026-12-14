package com.nhom10.appquanlysanbong.ui.courts

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.nhom10.appquanlysanbong.Navigator
import com.nhom10.appquanlysanbong.R
import com.nhom10.appquanlysanbong.data.Court
import com.nhom10.appquanlysanbong.data.Sport
import com.nhom10.appquanlysanbong.data.remote.ReceptionSport
import com.nhom10.appquanlysanbong.data.remote.SportCatalogRepository
import com.nhom10.appquanlysanbong.ui.common.sportFilters
import kotlinx.coroutines.Job
import com.nhom10.appquanlysanbong.data.courts.displayName
import com.nhom10.appquanlysanbong.data.remote.AuthResult
import com.nhom10.appquanlysanbong.data.remote.CustomerSocialRepository
import com.nhom10.appquanlysanbong.data.session.Role
import com.nhom10.appquanlysanbong.data.session.SessionStore
import kotlinx.coroutines.launch
import com.nhom10.appquanlysanbong.databinding.FragmentCourtListBinding
import com.nhom10.appquanlysanbong.databinding.ItemBannerBinding
import com.nhom10.appquanlysanbong.databinding.ItemCourtBinding
import com.nhom10.appquanlysanbong.ui.common.BottomNav
import com.nhom10.appquanlysanbong.ui.common.NavTab
import com.nhom10.appquanlysanbong.ui.common.WorkspaceContent.Tone
import com.nhom10.appquanlysanbong.ui.common.setSportArtwork
import com.nhom10.appquanlysanbong.ui.common.statusBadge
import com.nhom10.appquanlysanbong.ui.pass.PassMarketFragment
import com.nhom10.appquanlysanbong.ui.match.FindMatchFragment
import com.nhom10.appquanlysanbong.ui.football.FootballCourtListFragment
import com.nhom10.appquanlysanbong.ui.reception.CourtOperationsFragment
import com.nhom10.appquanlysanbong.ui.weather.WeatherFragment
/** KH-04 Danh sách sân (trang chủ): lọc theo môn, tìm theo tên, banner, bottom nav. */
class CourtListFragment : Fragment(R.layout.fragment_court_list) {

    private var _binding: FragmentCourtListBinding? = null
    private val binding get() = _binding!!

    private var selected: String? = null
    private var sports = emptyList<ReceptionSport>()
    private var courts: List<Court>? = null
    private var courtError: String? = null
    private var sportError: String? = null
    private var request: Job? = null

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        _binding = FragmentCourtListBinding.bind(view)
        if (savedInstanceState != null) selected = savedInstanceState.getString("sport")

        binding.tvGreeting.text = getString(R.string.home_greeting, SessionStore.current.name.substringAfterLast(' '))
        binding.tvWeather.text = "Đà Nẵng · Xem thời tiết"
        binding.weatherChip.setOnClickListener {
            (requireActivity() as Navigator).navigateTo(WeatherFragment())
        }
        binding.cardFootball.setOnClickListener {
            (requireActivity() as Navigator).navigateTo(FootballCourtListFragment())
        }
        binding.btnLiveCourts.setOnClickListener {
            (requireActivity() as Navigator).navigateTo(CourtOperationsFragment.forRole(Role.CUSTOMER))
        }

        binding.edtSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, st: Int, c: Int, a: Int) {}
            override fun onTextChanged(s: CharSequence?, st: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) = render()
        })

        bindBanner(
            binding.bannerMatch,
            getString(R.string.banner_match_title),
            getString(R.string.banner_match_sub, 0),
            getString(R.string.banner_match_cta)
        )
        bindBanner(
            binding.bannerPass,
            getString(R.string.banner_pass_title),
            getString(R.string.banner_pass_sub),
            getString(R.string.banner_pass_cta)
        )

        BottomNav.setup(binding.bottomNav, NavTab.HOME, requireActivity() as Navigator)

        render()
    }

    override fun onResume() {
        super.onResume()
        request?.cancel()
        courtError = null
        sportError = null
        render()
        request = viewLifecycleOwner.lifecycleScope.launch {
            launch {
                when (val result = SportCatalogRepository.sports()) {
                    is AuthResult.Success -> sports = result.data.orEmpty()
                    is AuthResult.Failure -> sportError = result.message
                }
                render()
            }
            launch {
                when (val result = CustomerSocialRepository.getCourts()) {
                    is AuthResult.Success -> courts = result.data.orEmpty()
                    is AuthResult.Failure -> { courts = null; courtError = result.message }
                }
                render()
            }
            launch {
                val matchesRes = CustomerSocialRepository.getMatches()
                if (_binding != null && isAdded && matchesRes is AuthResult.Success) {
                    val openCount = matchesRes.data.orEmpty().count { it.trangThai == "DANG_MO" }
                    binding.bannerMatch.tvBannerSub.text = getString(R.string.banner_match_sub, openCount)
                }
            }
        }
    }

    private fun bindBanner(banner: ItemBannerBinding, title: String, sub: String, cta: String) {
        banner.tvBannerTitle.text = title
        banner.tvBannerSub.text = sub
        banner.tvBannerCta.text = cta
        banner.root.setOnClickListener {
            if (title.contains("pass", ignoreCase = true)) {
                (requireActivity() as Navigator).navigateTo(PassMarketFragment())
            } else {
                (requireActivity() as Navigator).navigateAsRoot(FindMatchFragment())
            }
        }
    }

    private fun render() {
        val screen = _binding ?: return
        screen.sportFilters.sportFilters(sports, selected) {
            selected = it
            render()
        }
        val q = screen.edtSearch.text.toString().trim()
        val visible = courts.orEmpty().filter { court ->
            (selected == null || selected == court.maMon) &&
                (court.displayName.contains(q, ignoreCase = true) || court.id.contains(q, ignoreCase = true))
        }
        val football = visible.firstOrNull { it.maMon == Sport.FOOTBALL.code }
        val showFootball = selected == null && q.isEmpty() && football != null
        screen.cardFootball.visibility = if (showFootball) View.VISIBLE else View.GONE
        football?.let { screen.tvFootballSport.text = "Sân ${it.tenMon}" }
        screen.llCourts.removeAllViews()
        visible.filterNot { showFootball && it.maMon == Sport.FOOTBALL.code }
            .forEach { screen.llCourts.addView(createCourtCard(it)) }

        val error = courtError ?: sportError
        screen.tvEmpty.visibility = if (error != null || visible.isEmpty()) View.VISIBLE else View.GONE
        screen.tvEmpty.text = error ?: if (courts == null) "Đang tải danh sách sân…" else "Chưa tìm thấy sân phù hợp."
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString("sport", selected)
    }

    override fun onPause() {
        request?.cancel()
        super.onPause()
    }

    private fun createCourtCard(court: Court): View {
        val card = ItemCourtBinding.inflate(layoutInflater, binding.llCourts, false)
        card.ivCourtArt.setSportArtwork(court.maMon)
        card.tvCourtName.text = court.displayName
        card.tvCourtDesc.text = court.description
        card.tvCourtPrice.text = court.priceFrom

        card.tvCourtStatus.setText(if (court.available) R.string.status_available else R.string.status_in_use)
        card.tvCourtStatus.statusBadge(if (court.available) Tone.SUCCESS else Tone.NEUTRAL)

        card.root.setOnClickListener {
            (requireActivity() as Navigator).navigateTo(CourtDetailFragment.newInstance(court.id))
        }
        return card.root
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
