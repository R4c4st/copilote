# Le natif retrouve ces noms par JNI.
-keep class fr.rc4st.voix.Natif { *; }
# `morceau` n'est appelé que par le natif : sans cette règle R8 le retire, y compris des lambdas.
-keep interface fr.rc4st.voix.Natif$Rappel { *; }
-keepclassmembers class * implements fr.rc4st.voix.Natif$Rappel { boolean morceau(float[]); }
