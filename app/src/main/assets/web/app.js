(function ()
{
    'use strict';

    var csrfMeta = document.querySelector('meta[name="csrf"]');
    var fileInput = document.getElementById('file-input');
    var dropZone = document.getElementById('drop-zone');
    var uploadList = document.getElementById('upload-list');
    var deleteForm = document.getElementById('delete-form');
    var selectAll = document.getElementById('select-all');

    function setRow(row, text, state)
    {
        row.textContent = text;
        row.className = state || '';
    }

    function uploadOne(file)
    {
        return new Promise(function (resolve)
        {
            var row = document.createElement('li');
            uploadList.appendChild(row);
            setRow(row, file.name + ' — waiting');

            var request = new XMLHttpRequest();
            request.open('POST', '/upload?name=' + encodeURIComponent(file.name));
            request.setRequestHeader('X-CSRF-Token', csrfMeta.content);
            request.setRequestHeader('Content-Type', 'application/octet-stream');
            request.upload.onprogress = function (event)
            {
                if (event.lengthComputable)
                {
                    setRow(row, file.name + ' — ' + Math.round(event.loaded * 100 / event.total) + '%');
                }
            };
            request.onload = function ()
            {
                if (request.status === 200)
                {
                    setRow(row, file.name + ' — saved as ' + request.responseText, 'ok');
                    resolve(true);
                }
                else
                {
                    setRow(row, file.name + ' — failed: ' + request.responseText, 'error');
                    resolve(false);
                }
            };
            request.onerror = function ()
            {
                setRow(row, file.name + ' — failed: connection lost', 'error');
                resolve(false);
            };
            request.send(file);
        });
    }

    // One upload at a time keeps the frame's memory and CPU use low.
    async function uploadAll(files)
    {
        var allSaved = true;
        for (var i = 0; i < files.length; i++)
        {
            var saved = await uploadOne(files[i]);
            allSaved = allSaved && saved;
        }
        if (allSaved)
        {
            window.setTimeout(function () { window.location.reload(); }, 1000);
        }
    }

    if (fileInput)
    {
        fileInput.addEventListener('change', function ()
        {
            if (fileInput.files.length > 0)
            {
                uploadAll(Array.prototype.slice.call(fileInput.files));
                fileInput.value = '';
            }
        });
    }

    if (dropZone)
    {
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

    if (selectAll && deleteForm)
    {
        selectAll.addEventListener('change', function ()
        {
            var boxes = deleteForm.querySelectorAll('input[name="name"]');
            for (var i = 0; i < boxes.length; i++)
            {
                boxes[i].checked = selectAll.checked;
            }
        });
    }

    if (deleteForm)
    {
        deleteForm.addEventListener('submit', function (event)
        {
            var count = deleteForm.querySelectorAll('input[name="name"]:checked').length;
            if (count === 0)
            {
                event.preventDefault();
                window.alert('Select the photos to delete first.');
                return;
            }
            var question = 'Permanently delete ' + count + ' photo(s) from the frame\'s SD card? This cannot be undone.';
            if (!window.confirm(question))
            {
                event.preventDefault();
            }
        });
    }
})();
