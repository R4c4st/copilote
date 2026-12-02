package fr.rc4st.copilote;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Lot 71 · les réveils des veilles (échéance, rappel « toujours là ») et les boutons de leurs notifications (vu, encore un jour) */
public class VeilleRecepteur extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        if (i == null || i.getAction() == null) return;
        String id = i.getStringExtra("id");
        if (id == null || id.isEmpty()) return;
        try {
            switch (i.getAction()) {
                case Veilles.A_ECHEANCE: Veilles.echeance(c, id); break;
                case Veilles.A_RAPPEL: Veilles.rappel(c, id); break;
                case Veilles.A_VU: Veilles.vu(c, id); TempoNativePlugin.signal("veille"); break;
                case Veilles.A_PROLONGE: Veilles.prolonge(c, id, 24); TempoNativePlugin.signal("veille"); break;
                default: break;
            }
        } catch (Exception ignored) {}
    }
}
