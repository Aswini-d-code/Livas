package com.example.accident_detection

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.example.accident_detection.databinding.ActivityOnboardingBinding
import com.google.android.material.tabs.TabLayoutMediator

class OnboardingActivity : AppCompatActivity() {

    private lateinit var binding: ActivityOnboardingBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityOnboardingBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val pages = listOf(
            OnboardingPage(getString(R.string.onboarding_title_1), getString(R.string.onboarding_desc_1), android.R.drawable.ic_dialog_map),
            OnboardingPage(getString(R.string.onboarding_title_2), getString(R.string.onboarding_desc_2), android.R.drawable.ic_dialog_info),
            OnboardingPage(getString(R.string.onboarding_title_3), getString(R.string.onboarding_desc_3), android.R.drawable.ic_dialog_alert)
        )

        binding.viewPager.adapter = OnboardingAdapter(pages)
        TabLayoutMediator(binding.tabLayout, binding.viewPager) { _, _ -> }.attach()

        binding.btnAccept.setOnClickListener {
            // Mark onboarding as seen in SharedPreferences
            getSharedPreferences("LivasPrefs", MODE_PRIVATE)
                .edit().putBoolean("onboarding_complete", true).apply()
            
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
        }
    }

    data class OnboardingPage(val title: String, val desc: String, val image: Int)

    class OnboardingAdapter(private val pages: List<OnboardingPage>) : RecyclerView.Adapter<OnboardingAdapter.OnboardingViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): OnboardingViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_onboarding, parent, false)
            return OnboardingViewHolder(view)
        }

        override fun onBindViewHolder(holder: OnboardingViewHolder, position: Int) {
            val page = pages[position]
            holder.title.text = page.title
            holder.desc.text = page.desc
            holder.image.setImageResource(page.image)
        }

        override fun getItemCount(): Int = pages.size

        class OnboardingViewHolder(view: View) : RecyclerView.ViewHolder(view) {
            val title: TextView = view.findViewById(R.id.tvTitle)
            val desc: TextView = view.findViewById(R.id.tvDescription)
            val image: ImageView = view.findViewById(R.id.ivOnboarding)
        }
    }
}
