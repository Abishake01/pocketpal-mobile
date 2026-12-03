package com.pocketpal

import com.facebook.react.bridge.ReadableArray
import com.facebook.react.uimanager.SimpleViewManager
import com.facebook.react.uimanager.ThemedReactContext
import com.facebook.react.uimanager.annotations.ReactProp

class CompanionPreviewManager : SimpleViewManager<CompanionPreviewView>() {
    override fun getName() = "PocketPalCompanionPreview"
    override fun createViewInstance(ctx: ThemedReactContext) = CompanionPreviewView(ctx)

    @ReactProp(name = "characterId") fun setCharacterId(v: CompanionPreviewView, id: String?) { v.characterId = id ?: "spiderman" }
    @ReactProp(name = "webColor", customType = "Color") fun setWebColor(v: CompanionPreviewView, c: Int) { v.webColor = c; v.invalidate() }
    @ReactProp(name = "sizeDp", defaultInt = 64) fun setSizeDp(v: CompanionPreviewView, s: Int) { v.sizeDp = s }
    @ReactProp(name = "movementSpeed", defaultFloat = 1f) fun setMovementSpeed(v: CompanionPreviewView, s: Float) { v.movementSpeed = s }
    @ReactProp(name = "swingSpeed", defaultFloat = 1f) fun setSwingSpeed(v: CompanionPreviewView, s: Float) { v.swingSpeed = s }
    @ReactProp(name = "webLength", defaultFloat = 0.55f) fun setWebLength(v: CompanionPreviewView, s: Float) { v.webLength = s }
    @ReactProp(name = "hangingDepth", defaultFloat = 0.25f) fun setHangingDepth(v: CompanionPreviewView, s: Float) { v.hangingDepth = s }
    @ReactProp(name = "mode") fun setMode(v: CompanionPreviewView, m: String?) { v.mode = m ?: "floating" }
    @ReactProp(name = "frequency") fun setFrequency(v: CompanionPreviewView, f: String?) { v.frequency = f ?: "manual" }
    @ReactProp(name = "gestures", defaultBoolean = true) fun setGestures(v: CompanionPreviewView, b: Boolean) { v.gestures = b }
    @ReactProp(name = "reducedMotion") fun setReducedMotion(v: CompanionPreviewView, b: Boolean) { v.reducedMotion = b }

    override fun getCommandsMap(): Map<String, Int> = mapOf("play" to 1, "tap" to 2)
    override fun receiveCommand(root: CompanionPreviewView, commandId: String, args: ReadableArray?) {
        when (commandId) { "play" -> root.play(args?.getString(0) ?: "wave"); "tap" -> root.tap() }
    }
}
