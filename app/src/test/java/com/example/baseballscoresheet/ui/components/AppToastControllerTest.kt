package com.example.baseballscoresheet.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppToastControllerTest {

    @Test
    fun hostStack_followsLifoAndFallsBackOnDismiss() {
        val mainHost = AppToastController.nextHostId()
        val dialogHost = AppToastController.nextHostId()
        val nestedDialogHost = AppToastController.nextHostId()

        try {
            AppToastController.registerHost(mainHost)
            assertEquals(mainHost, AppToastController.activeHostId.value)

            AppToastController.registerHost(dialogHost)
            assertEquals(dialogHost, AppToastController.activeHostId.value)

            AppToastController.registerHost(nestedDialogHost)
            assertEquals(nestedDialogHost, AppToastController.activeHostId.value)

            // 中間ホストが先に破棄されても最上位ホストは維持される
            AppToastController.unregisterHost(dialogHost)
            assertEquals(nestedDialogHost, AppToastController.activeHostId.value)

            // 最上位ホストが破棄されると残りの最上位（mainHost）に戻る
            AppToastController.unregisterHost(nestedDialogHost)
            assertEquals(mainHost, AppToastController.activeHostId.value)

            AppToastController.unregisterHost(mainHost)
            assertNull(AppToastController.activeHostId.value)
        } finally {
            AppToastController.unregisterHost(nestedDialogHost)
            AppToastController.unregisterHost(dialogHost)
            AppToastController.unregisterHost(mainHost)
            AppToastController.dismiss()
        }
    }

    @Test
    fun showAndDismiss_updateCurrentMessageWithoutDroppingAcrossHostHandoff() {
        val mainHost = AppToastController.nextHostId()
        val dialogHost = AppToastController.nextHostId()

        try {
            AppToastController.registerHost(mainHost)
            AppToastController.registerHost(dialogHost)

            AppToast.success("保存しました")
            assertEquals("保存しました", AppToastController.current.value?.title)
            assertEquals(AppToastType.SUCCESS, AppToastController.current.value?.type)

            // Dialog が閉じても直前に発行したトーストは消えず親ホストへ引き継がれる
            AppToastController.unregisterHost(dialogHost)
            assertEquals(mainHost, AppToastController.activeHostId.value)
            assertEquals("保存しました", AppToastController.current.value?.title)

            AppToastController.dismiss()
            assertNull(AppToastController.current.value)
        } finally {
            AppToastController.unregisterHost(dialogHost)
            AppToastController.unregisterHost(mainHost)
            AppToastController.dismiss()
        }
    }
}
