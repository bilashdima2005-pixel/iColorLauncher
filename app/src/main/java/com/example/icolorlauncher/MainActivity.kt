package com.example.icolorlauncher

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.util.TypedValue
import android.view.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import kotlin.math.abs

data class AppInfo(
    val label: String,
    val packageName: String,
    val rawIcon: Drawable
)

class MainActivity : AppCompatActivity() {

    private lateinit var gridView: GridView
    private lateinit var searchBox: EditText
    private var allApps = listOf<AppInfo>()
    private var filteredApps = listOf<AppInfo>()
    private lateinit var adapter: AppAdapter
    private var currentTintColor: Int = Color.parseColor("#0A84FF")
    private var isTintEnabled: Boolean = true
    private lateinit var gestureDetector: GestureDetector

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("launcher_prefs", Context.MODE_PRIVATE)
        currentTintColor = prefs.getInt("tint_color", Color.parseColor("#0A84FF"))
        isTintEnabled = prefs.getBoolean("tint_enabled", true)

        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT

        val rootLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dpToPx(16), dpToPx(44), dpToPx(16), dpToPx(16))
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dpToPx(16))
        }

        searchBox = EditText(this).apply {
            hint = "Поиск приложений..."
            setHintTextColor(Color.LTGRAY)
            setTextColor(Color.WHITE)
            textSize = 15f
            setPadding(dpToPx(16), dpToPx(10), dpToPx(16), dpToPx(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#801C1C1E"))
                cornerRadius = dpToPx(14).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val colorBtn = TextView(this).apply {
            text = "🎨"
            textSize = 20f
            gravity = Gravity.CENTER
            setPadding(dpToPx(12), dpToPx(8), dpToPx(12), dpToPx(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#801C1C1E"))
                cornerRadius = dpToPx(14).toFloat()
            }
            val params = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            params.marginStart = dpToPx(10)
            layoutParams = params
            setOnClickListener { showColorPickerDialog() }
        }

        topBar.addView(searchBox)
        topBar.addView(colorBtn)
        rootLayout.addView(topBar)

        gridView = GridView(this).apply {
            numColumns = 4
            verticalSpacing = dpToPx(18)
            horizontalSpacing = dpToPx(10)
            isVerticalScrollBarEnabled = false
            selector = android.R.color.transparent
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }
        rootLayout.addView(gridView)
        setContentView(rootLayout)

        setupGestures()

        gridView.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            false
        }

        searchBox.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                val query = s.toString().lowercase().trim()
                filteredApps = if (query.isEmpty()) {
                    allApps
                } else {
                    allApps.filter { it.label.lowercase().contains(query) }
                }
                adapter.notifyDataSetChanged()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })

        gridView.setOnItemClickListener { _, view, position, _ ->
            val app = filteredApps[position]
            val launchIntent = packageManager.getLaunchIntentForPackage(app.packageName)
            if (launchIntent != null) {
                val options = ActivityOptions.makeClipRevealAnimation(
                    view, 0, 0, view.width, view.height
                )
                startActivity(launchIntent, options.toBundle())
            }
        }

        loadInstalledApps()
    }

    override fun onResume() {
        super.onResume()
        gridView.scaleX = 1.06f
        gridView.scaleY = 1.06f
        gridView.alpha = 0.7f
        gridView.animate()
            .scaleX(1.0f)
            .scaleY(1.0f)
            .alpha(1.0f)
            .setDuration(240)
            .start()
    }

    private fun setupGestures() {
        gestureDetector = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                showColorPickerDialog()
                return true
            }

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (e1 == null) return false
                val diffY = e2.y - e1.y
                val diffX = e2.x - e1.x

                if (abs(diffY) > abs(diffX) && abs(diffY) > 120 && abs(velocityY) > 150) {
                    if (diffY > 0 && !gridView.canScrollVertically(-1)) {
                        expandNotificationPanel()
                        return true
                    } else if (diffY < 0 && !gridView.canScrollVertically(1)) {
                        searchBox.requestFocus()
                        return true
                    }
                }
                return false
            }
        })
    }

    @SuppressLint("WrongConstant")
    private fun expandNotificationPanel() {
        try {
            val statusBarService = getSystemService("statusbar")
            val statusBarManager = Class.forName("android.app.StatusBarManager")
            val expandMethod = statusBarManager.getMethod("expandNotificationsPanel")
            expandMethod.invoke(statusBarService)
        } catch (e: Exception) {
            Toast.makeText(this, "Не удалось открыть шторку", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadInstalledApps() {
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = packageManager.queryIntentActivities(intent, 0)
        val appsList = mutableListOf<AppInfo>()

        for (info in resolveInfos) {
            if (info.activityInfo.packageName == packageName) continue
            val label = info.loadLabel(packageManager).toString()
            val pkg = info.activityInfo.packageName
            val icon = info.loadIcon(packageManager)
            appsList.add(AppInfo(label, pkg, icon))
        }

        allApps = appsList.sortedBy { it.label.lowercase() }
        filteredApps = allApps
        adapter = AppAdapter()
        gridView.adapter = adapter
    }

    private fun showColorPickerDialog() {
        val presets = arrayOf(
            "Оригинальные цвета (Без фильтра)",
            "Синий iOS (#0A84FF)",
            "Фиолетовый неон (#BF5AF2)",
            "Розовый (#FF375F)",
            "Оранжевый закат (#FF9F0A)",
            "Изумрудный (#30D158)",
            "Бирюзовый (#64D2FF)",
            "Золотой (#FFD60A)",
            "Строгий белый (#FFFFFF)"
        )
        val colors = intArrayOf(
            0,
            Color.parseColor("#0A84FF"),
            Color.parseColor("#BF5AF2"),
            Color.parseColor("#FF375F"),
            Color.parseColor("#FF9F0A"),
            Color.parseColor("#30D158"),
            Color.parseColor("#64D2FF"),
            Color.parseColor("#FFD60A"),
            Color.parseColor("#FFFFFF")
        )

        AlertDialog.Builder(this)
            .setTitle("Оттенок иконок (стиль iOS)")
            .setItems(presets) { _, which ->
                val prefs = getSharedPreferences("launcher_prefs", Context.MODE_PRIVATE).edit()
                if (which == 0) {
                    isTintEnabled = false
                    prefs.putBoolean("tint_enabled", false)
                } else {
                    isTintEnabled = true
                    currentTintColor = colors[which]
                    prefs.putBoolean("tint_enabled", true)
                    prefs.putInt("tint_color", currentTintColor)
                }
                prefs.apply()
                adapter.notifyDataSetChanged()
            }
            .show()
    }

    private fun createTintedIosIcon(drawable: Drawable, tintColor: Int): Drawable {
        val size = dpToPx(60)
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1C1C1E")
        }
        val rect = RectF(0f, 0f, size.toFloat(), size.toFloat())
        val radius = dpToPx(15).toFloat()
