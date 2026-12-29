(function ()
{
    'use strict';

    var csrfMeta = document.querySelector('meta[name="csrf"]');
    var fileInput = document.getElementById('file-input');
    var dropZone = document.getElementById('drop-zone');
    var uploadList = document.getElementById('upload-list');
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

    function crc32Hex(buffer)
    {
        var bytes = new Uint8Array(buffer);
        var crc = 0xFFFFFFFF;
        for (var i = 0; i < bytes.length; i++)
        {
            crc = CRC_TABLE[(crc ^ bytes[i]) & 0xFF] ^ (crc >>> 8);
        }
        return ((crc ^ 0xFFFFFFFF) >>> 0).toString(16).padStart(8, '0');
    }

    function createRow(file)
    {
        var row = document.createElement('li');
        var name = document.createElement('span');
        var status = document.createElement('span');
        var progress = document.createElement('progress');
        name.className = 'file-name';
        name.textContent = file.name;
        status.className = 'status';
        status.textContent = 'Waiting';
        progress.max = 100;
        progress.value = 0;
        row.appendChild(name);
        row.appendChild(status);
        row.appendChild(progress);
        uploadList.appendChild(row);
        return { row: row, status: status, progress: progress };
    }

    async function uploadOne(file)
    {
        var ui = createRow(file);
        ui.status.textContent = 'Checking';
        var checksum = crc32Hex(await file.arrayBuffer());
        return new Promise(function (resolve)
        {
            var request = new XMLHttpRequest();
            request.open('POST', '/upload?name=' + encodeURIComponent(file.name));
            request.setRequestHeader('X-CSRF-Token', csrfMeta.content);
            request.setRequestHeader('X-Content-CRC32', checksum);
            request.setRequestHeader('Content-Type', 'application/octet-stream');
            request.upload.onprogress = function (event)
            {
                if (event.lengthComputable)
                {
                    var percent = Math.round(event.loaded * 100 / event.total);
                    ui.progress.value = percent;
                    ui.status.textContent = percent + '%';
                    if (percent === 100)
                    {
                        ui.status.textContent = 'Verifying on the frame';
                    }
                }
            };
            request.onload = function ()
            {
                ui.progress.value = 100;
                if (request.status === 200)
                {
                    ui.row.className = 'ok';
                    ui.status.textContent = 'Saved · verified';
                    resolve(true);
                }
                else
                {
                    ui.row.className = 'error';
                    ui.status.textContent = request.responseText || 'Failed';
                    resolve(false);
                }
            };
            request.onerror = function ()
            {
                ui.row.className = 'error';
                ui.status.textContent = 'Connection lost';
                resolve(false);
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

    // One upload at a time keeps the frame's memory and CPU use low.
    async function uploadAll(files)
    {
        var saved = 0;
        for (var i = 0; i < files.length; i++)
        {
            if (await uploadOne(files[i]))
            {
                saved++;
            }
        }
        if (saved === 0)
        {
            return;
        }
        showToast(saved === 1 ? '1 photo uploaded' : saved + ' photos uploaded');
        if (saved === files.length)
        {
            window.setTimeout(function () { window.location.reload(); }, 1200);
        }
    }

    if (fileInput && dropZone)
    {
        dropZone.addEventListener('click', function () { fileInput.click(); });
        fileInput.addEventListener('change', function ()
        {
            if (fileInput.files.length > 0)
            {
                uploadAll(Array.prototype.slice.call(fileInput.files));
                fileInput.value = '';
            }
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
            uploadAll(Array.prototype.slice.call(event.dataTransfer.files));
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
