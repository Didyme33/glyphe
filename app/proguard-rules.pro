# Bergamot : fonctions natives liées par leur nom (com.didyme.verbatim.engine.Bergamot).
-keep class com.didyme.verbatim.engine.Bergamot { *; }
# Couche de prêt de Réserve : fonctions natives et rappel open() appelés par leur nom.
-keep class com.didyme.reserve.client.ReserveFs { *; }

# LiteRT-LM (traduction par Gemma) : classes lues par le code natif.
-keep class com.google.ai.edge.litertlm.** { *; }
