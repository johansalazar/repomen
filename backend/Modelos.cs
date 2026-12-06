using Google.Cloud.Firestore;

namespace ReportesApi;

[FirestoreData]
public class Reporte
{
    [FirestoreProperty] public string Id { get; set; } = Guid.NewGuid().ToString("N");
    [FirestoreProperty] public string Reportante { get; set; } = "";
    [FirestoreProperty] public string Documento { get; set; } = "";
    [FirestoreProperty] public string Telefono { get; set; } = "";
    [FirestoreProperty] public string Tipo { get; set; } = "";          // choque, atropello, volcamiento, otro
    [FirestoreProperty] public string Lugar { get; set; } = "";
    [FirestoreProperty] public string Descripcion { get; set; } = "";
    [FirestoreProperty] public bool Heridos { get; set; }
    [FirestoreProperty] public string FechaAccidente { get; set; } = "";  // ISO 8601
    /// <summary>Nombres de objeto de las fotos 1..4 (vacío si no se envió).</summary>
    [FirestoreProperty] public List<string> Fotos { get; set; } = new() { "", "", "", "" };
    [FirestoreProperty] public string CreadoUtc { get; set; } = DateTime.UtcNow.ToString("o");
    [FirestoreProperty] public string ActualizadoUtc { get; set; } = DateTime.UtcNow.ToString("o");
}

public record ReporteVista(string Id, string Reportante, string Documento, string Telefono, string Tipo,
    string Lugar, string Descripcion, bool Heridos, string FechaAccidente,
    IReadOnlyList<string?> Fotos, string CreadoUtc, string ActualizadoUtc);
