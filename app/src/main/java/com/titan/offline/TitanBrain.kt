fun getContactNumber(context: Context, name: String): String? {
    val contentResolver = context.contentResolver
    // Берем корень слова (первые 3-4 буквы) для поиска
    val searchRoot = if (name.length > 4) name.substring(0, 4) else name
    
    val cursor: Cursor? = contentResolver.query(
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
        arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME),
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
        arrayOf("%" + searchRoot + "%"),
        null
    )
    if (cursor != null && cursor.moveToFirst()) {
        val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
        val number = cursor.getString(numberIndex)
        cursor.close()
        return number
    }
    cursor?.close()
    return null
}
