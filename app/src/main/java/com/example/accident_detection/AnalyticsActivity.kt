package com.example.accident_detection

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import com.example.accident_detection.databinding.ActivityAnalyticsBinding
import com.github.mikephil.charting.data.BarData
import com.github.mikephil.charting.data.BarDataSet
import com.github.mikephil.charting.data.BarEntry

class AnalyticsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAnalyticsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAnalyticsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupToolbar()
        setupCharts()
    }

    private fun setupToolbar() {
        setSupportActionBar(binding.toolbarAnalytics)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        binding.toolbarAnalytics.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupCharts() {
        // Setup Safety Score Bar Chart
        val safetyEntries = mutableListOf<BarEntry>()
        safetyEntries.add(BarEntry(1f, 95f))
        safetyEntries.add(BarEntry(2f, 88f))
        safetyEntries.add(BarEntry(3f, 92f))
        safetyEntries.add(BarEntry(4f, 98f))
        safetyEntries.add(BarEntry(5f, 85f))

        val safetyDataSet = BarDataSet(safetyEntries, "Weekly Safety Score")
        binding.safetyBarChart.data = BarData(safetyDataSet)
        binding.safetyBarChart.invalidate()
    }
}
