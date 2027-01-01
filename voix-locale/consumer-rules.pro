# Le natif retrouve ces noms par JNI.
-keep class fr.rc4st.voix.Natif { *; }
-keepclassmembers class * implements fr.rc4st.voix.Natif$Rappel { boolean morceau(float[]); }
