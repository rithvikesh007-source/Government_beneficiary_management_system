# =============================================================================
#  Returns exit code 0 when MySQL accepts TCP connections on 127.0.0.1:3306,
#  otherwise 1. Uses a bounded socket connect so it never hangs.
# =============================================================================
$client = New-Object System.Net.Sockets.TcpClient
try {
    $async = $client.BeginConnect("127.0.0.1", 3306, $null, $null)
    if (-not $async.AsyncWaitHandle.WaitOne(1500)) {
        exit 1
    }
    $client.EndConnect($async)
    exit 0
} catch {
    exit 1
} finally {
    $client.Dispose()
}