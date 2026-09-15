class ResultadoBenchmark {
  final String nombreVideo;
  final String tecnologia; // Ej: "Java (4 Threads)" o "Flutter (1 Isolates)"
  final int tiempoExtraccion;
  final int tiempoML;
  final int tiempoTotal;
  final int cantidadFrames;
  final int carasDetectadas;

  ResultadoBenchmark({
    required this.nombreVideo,
    required this.tecnologia,
    required this.tiempoExtraccion,
    required this.tiempoML,
    required this.tiempoTotal,
    required this.cantidadFrames,
    required this.carasDetectadas,
  });

  // FPS_Total = (cantidadFrames * 1000) / tiempoTotal
  double get fpsTotal {
    if (tiempoTotal > 0 && cantidadFrames > 0) {
      return (cantidadFrames * 1000.0) / tiempoTotal;
    }
    return 0.0;
  }

  // Genera la fila exacta: Video,Tecnologia,Tiempo_Extraccion_ms,Tiempo_ML_ms,Tiempo_Total_ms,#frames,Caras_Detectadas,FPS_Total
  String generarLineaCsv() {
    return '$nombreVideo,$tecnologia,$tiempoExtraccion,$tiempoML,$tiempoTotal,$cantidadFrames,$carasDetectadas,${fpsTotal.toStringAsFixed(2)}';
  }
}