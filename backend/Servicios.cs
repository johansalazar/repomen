using System.Collections.Concurrent;
using Google.Cloud.Firestore;
using Google.Cloud.Storage.V1;

namespace ReportesApi;

// ---------- Persistencia de reportes ----------
public interface IRepositorio
{
    Task<Reporte> CrearAsync(Reporte r);
    Task<Reporte?> ObtenerAsync(string id);
    Task<IReadOnlyList<Reporte>> ListarAsync();
    Task<bool> ActualizarAsync(Reporte r);
    Task<bool> EliminarAsync(string id);
}

/// <summary>Modo local (sin nube): para desarrollar y probar sin credenciales.</summary>
public class RepositorioMemoria : IRepositorio
{
    readonly ConcurrentDictionary<string, Reporte> _d = new();
    public Task<Reporte> CrearAsync(Reporte r) { _d[r.Id] = r; return Task.FromResult(r); }
    public Task<Reporte?> ObtenerAsync(string id) => Task.FromResult(_d.GetValueOrDefault(id));
    public Task<IReadOnlyList<Reporte>> ListarAsync() =>
        Task.FromResult<IReadOnlyList<Reporte>>(_d.Values.OrderByDescending(x => x.CreadoUtc).ToList());
    public Task<bool> ActualizarAsync(Reporte r) { if (!_d.ContainsKey(r.Id)) return Task.FromResult(false); _d[r.Id] = r; return Task.FromResult(true); }
    public Task<bool> EliminarAsync(string id) => Task.FromResult(_d.TryRemove(id, out _));
}

/// <summary>Cloud Firestore (modo nativo): colección "reportes".</summary>
public class RepositorioFirestore : IRepositorio
{
    readonly CollectionReference _col;
    public RepositorioFirestore(string proyecto) => _col = FirestoreDb.Create(proyecto).Collection("reportes");

    public async Task<Reporte> CrearAsync(Reporte r) { await _col.Document(r.Id).SetAsync(r); return r; }

    public async Task<Reporte?> ObtenerAsync(string id)
    {
        var s = await _col.Document(id).GetSnapshotAsync();
        return s.Exists ? s.ConvertTo<Reporte>() : null;
    }

    public async Task<IReadOnlyList<Reporte>> ListarAsync()
    {
        var q = await _col.OrderByDescending("CreadoUtc").GetSnapshotAsync();
        return q.Documents.Select(d => d.ConvertTo<Reporte>()).ToList();
    }

    public async Task<bool> ActualizarAsync(Reporte r)
    {
        var doc = _col.Document(r.Id);
        if (!(await doc.GetSnapshotAsync()).Exists) return false;
        await doc.SetAsync(r);
        return true;
    }

    public async Task<bool> EliminarAsync(string id)
    {
        var doc = _col.Document(id);
        if (!(await doc.GetSnapshotAsync()).Exists) return false;
        await doc.DeleteAsync();
        return true;
    }
}

// ---------- Almacenamiento de fotos ----------
public interface IAlmacen
{
    Task GuardarAsync(string objeto, Stream contenido, string contentType);
    Task<(Stream Contenido, string ContentType)?> LeerAsync(string objeto);
    Task EliminarAsync(string objeto);
}

public class AlmacenLocal : IAlmacen
{
    readonly string _dir;
    public AlmacenLocal(string dir) { _dir = dir; Directory.CreateDirectory(dir); }
    string Ruta(string o) => Path.Combine(_dir, o.Replace('/', '_'));

    public async Task GuardarAsync(string objeto, Stream contenido, string contentType)
    {
        await using var f = File.Create(Ruta(objeto));
        await contenido.CopyToAsync(f);
        await File.WriteAllTextAsync(Ruta(objeto) + ".type", contentType);
    }

    public Task<(Stream, string)?> LeerAsync(string objeto)
    {
        if (!File.Exists(Ruta(objeto))) return Task.FromResult<(Stream, string)?>(null);
        var tipo = File.ReadAllText(Ruta(objeto) + ".type");
        return Task.FromResult<(Stream, string)?>((File.OpenRead(Ruta(objeto)), tipo));
    }

    public Task EliminarAsync(string objeto)
    {
        File.Delete(Ruta(objeto)); File.Delete(Ruta(objeto) + ".type");
        return Task.CompletedTask;
    }
}

/// <summary>Cloud Storage: bucket privado; las fotos se sirven a través de la API.</summary>
public class AlmacenCloudStorage : IAlmacen
{
    readonly StorageClient _c = StorageClient.Create();
    readonly string _bucket;
    public AlmacenCloudStorage(string bucket) => _bucket = bucket;

    public async Task GuardarAsync(string objeto, Stream contenido, string contentType) =>
        await _c.UploadObjectAsync(_bucket, objeto, contentType, contenido);

    public async Task<(Stream, string)?> LeerAsync(string objeto)
    {
        try
        {
            var ms = new MemoryStream();
            var meta = await _c.DownloadObjectAsync(_bucket, objeto, ms);
            ms.Position = 0;
            return (ms, meta.ContentType ?? "image/jpeg");
        }
        catch (Google.GoogleApiException e) when (e.HttpStatusCode == System.Net.HttpStatusCode.NotFound) { return null; }
    }

    public async Task EliminarAsync(string objeto)
    {
        try { await _c.DeleteObjectAsync(_bucket, objeto); }
        catch (Google.GoogleApiException e) when (e.HttpStatusCode == System.Net.HttpStatusCode.NotFound) { }
    }
}
