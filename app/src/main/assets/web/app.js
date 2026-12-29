(function ()
{
    'use strict';

    var csrfMeta = document.querySelector('meta[name="csrf"]');
    var fileInput = document.getElementById('file-input');
    var dropZone = document.getElementById('drop-zone');
    var uploadStatus = document.getElementById('upload-status');
    var uploadTitle = document.getElementById('upload-title');
    var uploadBytes = document.getElementById('upload-bytes');
    var uploadProgress = document.getElementById('upload-progress');
    var uploadDetail = document.getElementById('upload-detail');
    var uploadErrors = document.getElementById('upload-errors');
    var deleteForm = document.getElementById('delete-form');
    var selectAll = document.getElementById('select-all');
    var actionBar = document.getElementById('action-bar');
    var selectedCount = document.getElementById('selected-count');
    var clearSelection = document.getElementById('clear-selection');
    var lightbox = document.getElementById('lightbox');

    // ---- Upload -------------------------------------------------------------

    // CRC32 (IEEE). The frame recomputes it after writing to the SD card, so every upload is checked end to end.
    var CRC_TABLE = (function ()
    {
        var table = new Uint32Array(256);
        for (var n = 0; n < 256; n++)
        {
            var c = n;
            for (var k = 0; k < 8; k++)
            {
                if (c & 1)
                {
                    c = 0xEDB88320 ^ (c >>> 1);
                }
                else
                {
                    c = c >>> 1;
                }
            }
            table[n] = c >>> 0;
        }
        return table;
    })();

    var CHECKSUM_CHUNK_BYTES = 4 * 1024 * 1024;
    var UPLOAD_TIMEOUT_MILLIS = 5 * 60 * 1000;

    /** CRC32 of a file, read in small pieces so large photos do not need to fit in memory at once. */
    async function crc32Hex(file)
    {
        var crc = 0xFFFFFFFF;
        for (var offset = 0; offset < file.size; offset += CHECKSUM_CHUNK_BYTES)
        {
            var bytes = new Uint8Array(await file.slice(offset, offset + CHECKSUM_CHUNK_BYTES).arrayBuffer());
            for (var i = 0; i < bytes.length; i++)
            {
                crc = CRC_TABLE[(crc ^ bytes[i]) & 0xFF] ^ (crc >>> 8);
            }
        }
        return ((crc ^ 0xFFFFFFFF) >>> 0).toString(16).padStart(8, '0');
    }

    // One batch: every photo selected or dropped until the queue is empty, shown as a single progress bar.
    var queue = [];
    var running = false;
    var batch = newBatch();

    function newBatch()
    {
        return { total: 0, done: 0, failed: 0, skipped: 0, totalBytes: 0, doneBytes: 0 };
    }

    function megabytes(bytes)
    {
        return (bytes / 1048576).toFixed(1) + ' MB';
    }

    function showProgress(currentBytes, detail)
    {
        var sent = batch.doneBytes + currentBytes;
        var percent = 100;
        if (batch.totalBytes > 0)
        {
            percent = Math.round(sent * 100 / batch.totalBytes);
        }
        uploadTitle.textContent = 'Uploading ' + Math.min(batch.done + 1, batch.total) + ' of ' + batch.total;
        uploadBytes.textContent = megabytes(sent) + ' of ' + megabytes(batch.totalBytes) + ' · ' + percent + '%';
        uploadProgress.value = percent;
        uploadDetail.textContent = detail;
    }

    function addError(name, message)
    {
        var item = document.createElement('li');
        item.textContent = name + ': ' + message;
        uploadErrors.appendChild(item);
    }

    // Returned by uploadOne when an identical photo is already on the card.
    var ALREADY_ON_FRAME = {};

    async function alreadyOnFrame(file, checksum)
    {
        var query = '/has?name=' + encodeURIComponent(file.name) + '&size=' + file.size + '&crc=' + checksum;
        try
        {
            var response = await fetch(query, { credentials: 'same-origin' });
            return response.ok && (await response.text()) === 'yes';
        }
        catch (error)
        {
            return false;
        }
    }

    /**
     * Uploads one file. Resolves to null when it was saved and verified, ALREADY_ON_FRAME when an identical photo is
     * already on the card, or an error message.
     */
    async function uploadOne(file)
    {
        showProgress(0, file.name + ' · checking');
        var checksum;
        try
        {
            checksum = await crc32Hex(file);
        }
        catch (error)
        {
            // Typically a cloud placeholder (OneDrive, Google Photos…) that is not on this device yet.
            return 'this device could not read the file (' + error.name + ')';
        }
        if (await alreadyOnFrame(file, checksum))
        {
            return ALREADY_ON_FRAME;
        }
        return new Promise(function (resolve)
        {
            var request = new XMLHttpRequest();
            request.open('POST', '/upload?name=' + encodeURIComponent(file.name));
            request.setRequestHeader('X-CSRF-Token', csrfMeta.content);
            request.setRequestHeader('X-Content-CRC32', checksum);
            request.setRequestHeader('Content-Type', 'application/octet-stream');
            request.timeout = UPLOAD_TIMEOUT_MILLIS;
            request.upload.onprogress = function (event)
            {
                if (!event.lengthComputable)
                {
                    return;
                }
                if (event.loaded >= event.total)
                {
                    showProgress(event.loaded, file.name + ' · verifying on the frame');
                }
                else
                {
                    showProgress(event.loaded, file.name);
                }
            };
            request.onload = function ()
            {
                if (request.status === 200)
                {
                    resolve(null);
                }
                else
                {
                    resolve(request.responseText || 'failed');
                }
            };
            request.onerror = function ()
            {
                resolve('connection lost');
            };
            request.ontimeout = function ()
            {
                resolve('the frame did not answer in time');
            };
            request.send(file);
        });
    }

    function showToast(text)
    {
        var toast = document.createElement('div');
        toast.className = 'toast';
        toast.setAttribute('role', 'status');
        toast.textContent = text;
        document.body.appendChild(toast);
        window.setTimeout(function () { toast.remove(); }, 4000);
    }

    function enqueue(files)
    {
        if (files.length === 0)
        {
            return;
        }
        if (!running)
        {
            batch = newBatch();
            uploadErrors.textContent = '';
        }
        files.forEach(function (file)
        {
            queue.push(file);
            batch.total++;
            batch.totalBytes += file.size;
        });
        uploadStatus.hidden = false;
        if (!running)
        {
            runQueue();
        }
    }

    // One upload at a time keeps the frame's memory and CPU use low.
    async function runQueue()
    {
        running = true;
        while (queue.length > 0)
        {
            var file = queue.shift();
            var error;
            try
            {
                error = await uploadOne(file);
            }
            catch (unexpected)
            {
                error = String(unexpected);
            }
            batch.done++;
            batch.doneBytes += file.size;
            if (error === ALREADY_ON_FRAME)
            {
                batch.skipped++;
            }
            else if (error !== null)
            {
                batch.failed++;
                addError(file.name, error);
            }
        }
        running = false;
        finishBatch();
    }

    function finishBatch()
    {
        var saved = batch.total - batch.failed - batch.skipped;
        var summary = saved + (saved === 1 ? ' photo' : ' photos') + ' uploaded and verified';
        if (batch.skipped > 0)
        {
            summary += ' · ' + batch.skipped + ' already on the frame';
        }
        if (batch.failed > 0)
        {
            summary += ' · ' + batch.failed + ' failed';
        }
        uploadTitle.textContent = summary;
        uploadBytes.textContent = megabytes(batch.totalBytes);
        uploadProgress.value = 100;
        uploadDetail.textContent = '';
        if (saved > 0)
        {
            showToast(summary);
        }
        if (batch.failed === 0)
        {
            window.setTimeout(function () { window.location.reload(); }, 1200);
        }
    }

    if (fileInput && dropZone)
    {
        dropZone.addEventListener('click', function () { fileInput.click(); });
        fileInput.addEventListener('change', function ()
        {
            enqueue(Array.prototype.slice.call(fileInput.files));
            fileInput.value = '';
        });
        dropZone.addEventListener('dragover', function (event)
        {
            event.preventDefault();
            dropZone.classList.add('dragging');
        });
        dropZone.addEventListener('dragleave', function ()
        {
            dropZone.classList.remove('dragging');
        });
        dropZone.addEventListener('drop', function (event)
        {
            event.preventDefault();
            dropZone.classList.remove('dragging');
            enqueue(Array.prototype.slice.call(event.dataTransfer.files));
        });
    }

    // ---- Selection and delete -------------------------------------------------

    function boxes()
    {
        return deleteForm.querySelectorAll('input[name="name"]');
    }

    function updateSelection()
    {
        var all = boxes();
        var count = 0;
        for (var i = 0; i < all.length; i++)
        {
            all[i].closest('.tile').classList.toggle('selected', all[i].checked);
            if (all[i].checked)
            {
                count++;
            }
        }
        selectedCount.textContent = count + ' selected';
        actionBar.hidden = count === 0;
        selectAll.checked = count > 0 && count === all.length;
    }

    function setAll(checked)
    {
        var all = boxes();
        for (var i = 0; i < all.length; i++)
        {
            all[i].checked = checked;
        }
        updateSelection();
    }

    if (deleteForm)
    {
        deleteForm.addEventListener('change', updateSelection);
        selectAll.addEventListener('change', function () { setAll(selectAll.checked); });
        clearSelection.addEventListener('click', function () { setAll(false); });
        deleteForm.addEventListener('submit', function (event)
        {
            var count = deleteForm.querySelectorAll('input[name="name"]:checked').length;
            var question = 'Permanently delete ' + count + (count === 1 ? ' photo' : ' photos') +
                ' from the frame\'s SD card? This cannot be undone.';
            if (count === 0 || !window.confirm(question))
            {
                event.preventDefault();
            }
        });
    }

    // ---- Photo viewer ---------------------------------------------------------

    if (lightbox)
    {
        var links = Array.prototype.slice.call(document.querySelectorAll('.photo-link'));
        var image = document.getElementById('lightbox-image');
        var caption = document.getElementById('lightbox-caption');
        var current = 0;
        var touchStartX = null;

        var open = function (index)
        {
            current = (index + links.length) % links.length;
            image.src = links[current].href;
            caption.textContent = links[current].dataset.name;
            lightbox.hidden = false;
        };

        var close = function ()
        {
            lightbox.hidden = true;
            image.removeAttribute('src');
        };

        links.forEach(function (link, index)
        {
            link.addEventListener('click', function (event)
            {
                event.preventDefault();
                open(index);
            });
        });

        lightbox.querySelector('.lb-close').addEventListener('click', close);
        lightbox.querySelector('.lb-prev').addEventListener('click', function () { open(current - 1); });
        lightbox.querySelector('.lb-next').addEventListener('click', function () { open(current + 1); });
        lightbox.addEventListener('click', function (event)
        {
            if (event.target === lightbox)
            {
                close();
            }
        });

        document.addEventListener('keydown', function (event)
        {
            if (lightbox.hidden)
            {
                return;
            }
            if (event.key === 'Escape')
            {
                close();
            }
            else if (event.key === 'ArrowLeft')
            {
                open(current - 1);
            }
            else if (event.key === 'ArrowRight')
            {
                open(current + 1);
            }
        });

        lightbox.addEventListener('touchstart', function (event)
        {
            touchStartX = event.touches[0].clientX;
        }, { passive: true });
        lightbox.addEventListener('touchend', function (event)
        {
            if (touchStartX === null)
            {
                return;
            }
            var dx = event.changedTouches[0].clientX - touchStartX;
            touchStartX = null;
            if (Math.abs(dx) > 60)
            {
                open(dx < 0 ? current + 1 : current - 1);
            }
        });
    }
})();
